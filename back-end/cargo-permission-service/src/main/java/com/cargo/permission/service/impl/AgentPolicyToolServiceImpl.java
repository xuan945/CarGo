package com.cargo.permission.service.impl;

import com.cargo.common.exception.BusinessException;
import com.cargo.permission.dto.AbacPackageDocument;
import com.cargo.permission.dto.AgentPolicyBehavior;
import com.cargo.permission.dto.AgentPolicyRequests;
import com.cargo.permission.dto.AgentPolicyResponses;
import com.cargo.permission.dto.AuthorizationCheckRequest;
import com.cargo.permission.dto.PermissionPair;
import com.cargo.permission.repository.AgentPolicyExecutionRepository;
import com.cargo.permission.service.AgentPolicyToolService;
import com.cargo.permission.service.AuthorizationService;
import com.cargo.permission.service.InternalPermissionIdentityService;
import com.cargo.permission.service.PermissionConfigurationService;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Agent 权限沙箱和执行服务
 *
 * 本实现只接受固定白名单行为，所有实时 before 快照和逆操作均由服务端生成。
 * Python Agent 不持有数据库连接，也不能提交 SQL。执行失败时当前事务整体回滚；
 * 执行后的接口验证失败时，可按持久化日志逆序恢复。
 */
@Service
public class AgentPolicyToolServiceImpl implements AgentPolicyToolService {
    private static final Set<String> OPERATIONS = Set.of(
            "REPLACE_ROLE_PERMISSIONS",
            "SAVE_ABAC_PACKAGE",
            "DELETE_ABAC_PACKAGE"
    );

    private final PermissionConfigurationService configurationService;
    private final AuthorizationService authorizationService;
    private final InternalPermissionIdentityService identityService;
    private final AgentPolicyExecutionRepository repository;
    private final ObjectMapper objectMapper;
    private final Validator validator;

    /** 创建受信 Agent 权限工具服务。 */
    public AgentPolicyToolServiceImpl(
            PermissionConfigurationService configurationService,
            AuthorizationService authorizationService,
            InternalPermissionIdentityService identityService,
            AgentPolicyExecutionRepository repository,
            ObjectMapper objectMapper,
            Validator validator
    ) {
        this.configurationService = configurationService;
        this.authorizationService = authorizationService;
        this.identityService = identityService;
        this.repository = repository;
        this.objectMapper = objectMapper;
        this.validator = validator;
    }

    /** 返回 Agent 风险分析所需的当前租户权限快照。 */
    @Override
    public Map<String, Object> snapshot(long tenantId) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("model", configurationService.getModel());
        result.put("bindings", configurationService.getBindings(tenantId));
        result.put("abacPackages", configurationService.getPackages(tenantId));
        Map<Long, List<PermissionPair>> rolePermissions = new LinkedHashMap<>();
        configurationService.getBindings(tenantId).stream()
                .map(binding -> binding.roleId())
                .distinct()
                .forEach(roleId -> rolePermissions.put(
                        roleId,
                        configurationService.getRolePermissions(tenantId, roleId)
                ));
        result.put("rolePermissions", rolePermissions);
        return result;
    }

    /** 校验行为结构、目录引用和预期影响，不写入权限数据。 */
    @Override
    public AgentPolicyResponses.Simulation simulate(AgentPolicyRequests.Simulation request) {
        requireAgentPermission(request.actorUserId(), request.tenantId(), "EXECUTE");
        List<String> issues = new ArrayList<>();
        List<Map<String, Object>> changes = new ArrayList<>();
        List<Map<String, Object>> checks = new ArrayList<>();
        Set<String> behaviorIds = new java.util.HashSet<>();

        for (AgentPolicyBehavior behavior : request.behaviors()) {
            String operation = normalizeOperation(behavior.operation());
            if (!behaviorIds.add(behavior.behaviorId())) {
                issues.add("行为标识重复：" + behavior.behaviorId());
                continue;
            }
            try {
                switch (operation) {
                    case "REPLACE_ROLE_PERMISSIONS" -> simulateRolePermissions(
                            request.tenantId(), behavior, changes, checks);
                    case "SAVE_ABAC_PACKAGE" -> simulateSavePackage(
                            request.tenantId(), behavior, changes);
                    case "DELETE_ABAC_PACKAGE" -> simulateDeletePackage(
                            request.tenantId(), behavior, changes);
                    default -> issues.add("不支持的行为：" + operation);
                }
            } catch (RuntimeException exception) {
                issues.add(behavior.behaviorId() + "：" + exception.getMessage());
            }
        }
        return new AgentPolicyResponses.Simulation(
                issues.isEmpty(),
                issues,
                changes,
                checks
        );
    }

    /** 事务执行已确认的行为，并在每个副作用前保存服务端逆操作。 */
    @Override
    @Transactional
    public AgentPolicyResponses.Execution execute(AgentPolicyRequests.Execution request) {
        requireAgentPermission(request.actorUserId(), request.tenantId(), "EXECUTE");
        AgentPolicyResponses.Simulation simulation = simulate(new AgentPolicyRequests.Simulation(
                request.tenantId(), request.actorUserId(), request.behaviors()
        ));
        if (!simulation.allowed()) {
            throw invalid("AGENT_POLICY_SIMULATION_FAILED", String.join("；", simulation.issues()));
        }

        List<String> appliedIds = new ArrayList<>();
        int sequence = 0;
        for (AgentPolicyBehavior behavior : request.behaviors()) {
            sequence++;
            if (repository.countApplied(
                    request.tenantId(), request.runId(), behavior.behaviorId()) > 0) {
                appliedIds.add(behavior.behaviorId());
                continue;
            }
            InverseAction inverse = buildInverse(request.tenantId(), behavior);
            AgentPolicyExecutionRepository.JournalWrite write = new AgentPolicyExecutionRepository.JournalWrite();
            write.runId = request.runId();
            write.tenantId = request.tenantId();
            write.actorUserId = request.actorUserId();
            write.behaviorId = behavior.behaviorId();
            write.sequenceNo = sequence;
            write.operation = normalizeOperation(behavior.operation());
            write.requestJson = writeJson(behavior);
            write.inverseJson = writeJson(inverse);
            repository.insertPrepared(write);

            Object result = applyBehavior(request.tenantId(), behavior);
            repository.markApplied(
                    request.tenantId(),
                    request.runId(),
                    behavior.behaviorId(),
                    writeJson(result)
            );
            appliedIds.add(behavior.behaviorId());
        }
        return new AgentPolicyResponses.Execution(true, appliedIds.size(), appliedIds);
    }

    /** 调用真实 Casbin 判断接口验证预期允许和拒绝结果。 */
    @Override
    public AgentPolicyResponses.Verification verify(AgentPolicyRequests.Verification request) {
        List<AgentPolicyResponses.CheckResult> results = new ArrayList<>();
        for (AgentPolicyRequests.Check check : safe(request.checks())) {
            String[] code = splitPermissionCode(check.permissionCode());
            var decision = authorizationService.check(new AuthorizationCheckRequest(
                    check.userId(),
                    request.tenantId(),
                    code[0] + ":" + code[1],
                    code[0],
                    check.organizationId()
            ));
            boolean passed = decision.allowed() == check.expectedAllowed();
            results.add(new AgentPolicyResponses.CheckResult(
                    check.userId(),
                    check.permissionCode(),
                    check.expectedAllowed(),
                    decision.allowed(),
                    passed,
                    decision.reason()
            ));
        }
        return new AgentPolicyResponses.Verification(
                results.stream().allMatch(AgentPolicyResponses.CheckResult::passed),
                results
        );
    }

    /** 按执行日志逆序恢复所有尚未回滚的行为。 */
    @Override
    @Transactional
    public AgentPolicyResponses.Rollback rollback(AgentPolicyRequests.Rollback request) {
        requireAgentPermission(request.actorUserId(), request.tenantId(), "EXECUTE");
        int count = 0;
        for (AgentPolicyExecutionRepository.JournalRow row : repository.findAppliedReverse(
                request.tenantId(), request.runId())) {
            InverseAction inverse = readJson(row.inverseJson(), InverseAction.class);
            applyInverse(request.tenantId(), inverse);
            repository.markRolledBack(row.id());
            count++;
        }
        return new AgentPolicyResponses.Rollback(true, count);
    }

    /** 模拟角色权限矩阵替换，并生成受影响用户的正反向检查。 */
    private void simulateRolePermissions(
            long tenantId,
            AgentPolicyBehavior behavior,
            List<Map<String, Object>> changes,
            List<Map<String, Object>> checks
    ) {
        long roleId = requiredLong(behavior.target(), "roleId");
        if (repository.countAssignableRole(tenantId, roleId) == 0) {
            throw new IllegalArgumentException("目标角色不存在或不属于当前租户");
        }
        List<PermissionPair> before = configurationService.getRolePermissions(tenantId, roleId);
        List<PermissionPair> after = readList(behavior.after(), new TypeReference<>() { });
        validatePermissionPairs(after);
        changes.add(Map.of(
                "behaviorId", behavior.behaviorId(),
                "operation", behavior.operation(),
                "roleId", roleId,
                "affectedUsers", repository.countAffectedUsers(tenantId, roleId),
                "before", before,
                "after", after
        ));
        List<Long> users = repository.findAffectedUsers(tenantId, roleId);
        Map<String, PermissionPair> relevantPermissions = new LinkedHashMap<>();
        before.forEach(permission -> relevantPermissions.put(permissionKey(permission), permission));
        after.forEach(permission -> relevantPermissions.put(permissionKey(permission), permission));
        Set<String> afterKeys = after.stream()
                .map(this::permissionKey)
                .collect(java.util.stream.Collectors.toSet());
        for (Long userId : users) {
            for (PermissionPair permission : relevantPermissions.values()) {
                boolean grantedByTargetRole = afterKeys.contains(permissionKey(permission));
                boolean grantedByAnotherRole = repository.countPermissionFromOtherRoles(
                        tenantId,
                        userId,
                        roleId,
                        permission.resourceType(),
                        permission.actionCode()
                ) > 0;
                boolean platformAdministrator = identityService.isPlatformSuperAdministrator(userId);
                checks.add(Map.of(
                        "userId", userId,
                        "permissionCode", permission.resourceType() + ":" + permission.actionCode(),
                        "expectedAllowed",
                        grantedByTargetRole || grantedByAnotherRole || platformAdministrator
                ));
            }
        }
    }

    /** 模拟权限包保存，并使用 Bean Validation 校验结构。 */
    private void simulateSavePackage(
            long tenantId,
            AgentPolicyBehavior behavior,
            List<Map<String, Object>> changes
    ) {
        AbacPackageDocument document = readJson(behavior.after(), AbacPackageDocument.class);
        validate(document);
        AbacPackageDocument before = document.id() == null
                ? null
                : findPackage(tenantId, document.id());
        Map<String, Object> change = new LinkedHashMap<>();
        change.put("behaviorId", behavior.behaviorId());
        change.put("operation", behavior.operation());
        change.put("before", before);
        change.put("after", document);
        changes.add(change);
    }

    /** 模拟权限包删除并确认目标存在。 */
    private void simulateDeletePackage(
            long tenantId,
            AgentPolicyBehavior behavior,
            List<Map<String, Object>> changes
    ) {
        long packageId = requiredLong(behavior.target(), "packageId");
        AbacPackageDocument before = findPackage(tenantId, packageId);
        changes.add(Map.of(
                "behaviorId", behavior.behaviorId(),
                "operation", behavior.operation(),
                "before", before
        ));
    }

    /** 根据实时权限数据创建可靠逆操作，不信任模型提交的 before。 */
    private InverseAction buildInverse(long tenantId, AgentPolicyBehavior behavior) {
        String operation = normalizeOperation(behavior.operation());
        return switch (operation) {
            case "REPLACE_ROLE_PERMISSIONS" -> {
                long roleId = requiredLong(behavior.target(), "roleId");
                yield new InverseAction(
                        "REPLACE_ROLE_PERMISSIONS",
                        Map.of("roleId", roleId),
                        objectMapper.valueToTree(configurationService.getRolePermissions(tenantId, roleId))
                );
            }
            case "SAVE_ABAC_PACKAGE" -> {
                AbacPackageDocument document = readJson(behavior.after(), AbacPackageDocument.class);
                if (document.id() == null) {
                    yield new InverseAction(
                            "DELETE_ABAC_PACKAGE",
                            Map.of("packageCode", document.code()),
                            null
                    );
                }
                yield new InverseAction(
                        "SAVE_ABAC_PACKAGE",
                        Map.of("packageId", document.id()),
                        objectMapper.valueToTree(findPackage(tenantId, document.id()))
                );
            }
            case "DELETE_ABAC_PACKAGE" -> {
                long packageId = requiredLong(behavior.target(), "packageId");
                yield new InverseAction(
                        "SAVE_ABAC_PACKAGE",
                        Map.of("packageId", packageId),
                        objectMapper.valueToTree(findPackage(tenantId, packageId))
                );
            }
            default -> throw invalid("AGENT_OPERATION_NOT_ALLOWED", "Agent 行为不在白名单中");
        };
    }

    /** 执行一个已经通过模拟校验的白名单行为。 */
    private Object applyBehavior(long tenantId, AgentPolicyBehavior behavior) {
        return switch (normalizeOperation(behavior.operation())) {
            case "REPLACE_ROLE_PERMISSIONS" -> {
                long roleId = requiredLong(behavior.target(), "roleId");
                List<PermissionPair> permissions = readList(
                        behavior.after(), new TypeReference<>() { });
                configurationService.replaceRolePermissions(tenantId, roleId, permissions);
                yield Map.of("roleId", roleId, "permissionCount", permissions.size());
            }
            case "SAVE_ABAC_PACKAGE" -> configurationService.savePackage(
                    tenantId, readJson(behavior.after(), AbacPackageDocument.class));
            case "DELETE_ABAC_PACKAGE" -> {
                long packageId = requiredLong(behavior.target(), "packageId");
                configurationService.deletePackage(tenantId, packageId);
                yield Map.of("packageId", packageId);
            }
            default -> throw invalid("AGENT_OPERATION_NOT_ALLOWED", "Agent 行为不在白名单中");
        };
    }

    /** 执行服务端保存的逆操作。 */
    private void applyInverse(long tenantId, InverseAction inverse) {
        switch (inverse.operation()) {
            case "REPLACE_ROLE_PERMISSIONS" -> configurationService.replaceRolePermissions(
                    tenantId,
                    ((Number) inverse.target().get("roleId")).longValue(),
                    readList(inverse.after(), new TypeReference<>() { })
            );
            case "SAVE_ABAC_PACKAGE" -> configurationService.savePackage(
                    tenantId,
                    readJson(inverse.after(), AbacPackageDocument.class)
            );
            case "DELETE_ABAC_PACKAGE" -> {
                Object packageId = inverse.target().get("packageId");
                if (packageId != null) {
                    configurationService.deletePackage(tenantId, ((Number) packageId).longValue());
                    return;
                }
                String packageCode = String.valueOf(inverse.target().get("packageCode"));
                configurationService.getPackages(tenantId).stream()
                        .filter(item -> item.code().equals(packageCode))
                        .findFirst()
                        .ifPresent(item -> configurationService.deletePackage(tenantId, item.id()));
            }
            default -> throw invalid("AGENT_ROLLBACK_INVALID", "执行日志包含未知逆操作");
        }
    }

    /** 校验角色权限引用全部来自当前激活业务模型。 */
    private void validatePermissionPairs(List<PermissionPair> permissions) {
        Map<String, Set<String>> catalog = new LinkedHashMap<>();
        configurationService.getModel().resources().stream()
                .filter(resource -> "ACTIVE".equals(resource.status()))
                .forEach(resource -> catalog.put(
                        resource.resourceType().toLowerCase(Locale.ROOT),
                        resource.actionCodes().stream()
                                .map(value -> value.toUpperCase(Locale.ROOT))
                                .collect(java.util.stream.Collectors.toSet())
                ));
        for (PermissionPair permission : permissions) {
            String resource = permission.resourceType().toLowerCase(Locale.ROOT);
            String action = permission.actionCode().toUpperCase(Locale.ROOT);
            if (!catalog.getOrDefault(resource, Set.of()).contains(action)) {
                throw new IllegalArgumentException("资源或动作未在业务建模器登记：" + resource + ":" + action);
            }
        }
    }

    /** 检查调用人具有 Agent 权限执行动作，平台超级管理员继续由授权中心放行。 */
    private void requireAgentPermission(long userId, long tenantId, String action) {
        var decision = authorizationService.check(new AuthorizationCheckRequest(
                userId, tenantId, "ai_agent:" + action, "ai_agent", null));
        if (!decision.allowed()) {
            throw new BusinessException(
                    "AGENT_POLICY_EXECUTION_DENIED",
                    "当前用户没有 Agent 权限执行能力",
                    HttpStatus.FORBIDDEN
            );
        }
    }

    /** 按租户读取一个权限包，不泄露其他租户数据。 */
    private AbacPackageDocument findPackage(long tenantId, long packageId) {
        return configurationService.getPackages(tenantId).stream()
                .filter(item -> item.id() == packageId)
                .findFirst()
                .orElseThrow(() -> invalid("ABAC_PACKAGE_NOT_FOUND", "ABAC 权限包不存在"));
    }

    /** 规范化并校验白名单操作编码。 */
    private String normalizeOperation(String operation) {
        String value = operation.trim().toUpperCase(Locale.ROOT);
        if (!OPERATIONS.contains(value)) {
            throw invalid("AGENT_OPERATION_NOT_ALLOWED", "Agent 行为不在白名单中");
        }
        return value;
    }

    /** 从目标对象读取必填正整数。 */
    private long requiredLong(JsonNode node, String field) {
        JsonNode value = node == null ? null : node.get(field);
        if (value == null || !value.canConvertToLong() || value.longValue() <= 0) {
            throw new IllegalArgumentException("缺少有效目标字段：" + field);
        }
        return value.longValue();
    }

    /** 拆分并规范化资源动作编码。 */
    private String[] splitPermissionCode(String permissionCode) {
        int separator = permissionCode.indexOf(':');
        if (separator <= 0 || separator == permissionCode.length() - 1) {
            throw new IllegalArgumentException("权限编码必须使用资源:动作格式");
        }
        return new String[] {
                permissionCode.substring(0, separator).trim().toLowerCase(Locale.ROOT),
                permissionCode.substring(separator + 1).trim().toUpperCase(Locale.ROOT)
        };
    }

    /** 生成资源动作二元组的稳定比较键。 */
    private String permissionKey(PermissionPair permission) {
        return permission.resourceType().trim().toLowerCase(Locale.ROOT)
                + ":"
                + permission.actionCode().trim().toUpperCase(Locale.ROOT);
    }

    /** 使用 Bean Validation 校验模型转换后的权限包。 */
    private <T> void validate(T value) {
        Set<ConstraintViolation<T>> violations = validator.validate(value);
        if (!violations.isEmpty()) {
            throw new IllegalArgumentException(violations.iterator().next().getMessage());
        }
    }

    /** 将 JSON 节点转换为确定类型。 */
    private <T> T readJson(JsonNode value, Class<T> type) {
        if (value == null || value.isNull()) {
            throw new IllegalArgumentException("行为缺少 after 数据");
        }
        try {
            return objectMapper.treeToValue(value, type);
        } catch (JsonProcessingException exception) {
            throw new IllegalArgumentException("行为数据格式无效", exception);
        }
    }

    /** 将执行日志中的 JSON 文本转换为确定类型。 */
    private <T> T readJson(String value, Class<T> type) {
        try {
            return objectMapper.readValue(value, type);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Agent 执行日志格式无效", exception);
        }
    }

    /** 将 JSON 节点转换为泛型列表。 */
    private <T> T readList(JsonNode value, TypeReference<T> type) {
        if (value == null || !value.isArray()) {
            throw new IllegalArgumentException("行为 after 必须是数组");
        }
        try {
            return objectMapper.convertValue(value, type);
        } catch (IllegalArgumentException exception) {
            throw new IllegalArgumentException("行为列表格式无效", exception);
        }
    }

    /** 序列化执行请求、逆操作或响应。 */
    private String writeJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Agent 行为序列化失败", exception);
        }
    }

    /** 将可空列表转换为空列表。 */
    private <T> List<T> safe(List<T> value) {
        return value == null ? List.of() : value;
    }

    /** 创建统一的可预期业务异常。 */
    private BusinessException invalid(String code, String message) {
        return new BusinessException(code, message, HttpStatus.BAD_REQUEST);
    }

    /** 服务端持久化的逆操作，不接收模型输入。 */
    private record InverseAction(String operation, Map<String, Object> target, JsonNode after) { }
}
