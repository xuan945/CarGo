package com.cargo.permission.service.impl;

import com.cargo.common.exception.BusinessException;
import com.cargo.common.time.BusinessTime;
import com.cargo.permission.dto.AbacPackageDocument;
import com.cargo.permission.dto.AbacResolveRequest;
import com.cargo.permission.dto.AbacResolveResponse;
import com.cargo.permission.dto.PermissionModelDocument;
import com.cargo.permission.dto.RoleBindingRequest;
import com.cargo.permission.dto.RoleBindingResponse;
import com.cargo.permission.dto.CreatePlatformRoleRequest;
import com.cargo.permission.dto.UpdatePlatformRoleRequest;
import com.cargo.permission.dto.TenantSensitiveFieldDocument;
import com.cargo.permission.entity.PermissionRole;
import com.cargo.permission.repository.AbacPackageRepository;
import com.cargo.permission.repository.PermissionConfigurationRepository;
import com.cargo.permission.repository.PermissionRoleRepository;
import com.cargo.permission.repository.SchemaScanRepository;
import com.cargo.permission.repository.TenantSensitiveFieldRepository;
import com.cargo.permission.dto.PermissionPair;
import com.cargo.permission.service.PermissionConfigurationService;
import com.cargo.permission.service.AbacOrganizationScopeResolver;
import com.cargo.permission.casbin.CasbinPolicyReloader;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.time.LocalTime;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 新版业务建模器与租户权限配置业务实现
 *
 * 平台模型直接写入规范化表，不再创建草稿、发布版本或回滚快照
 */
@Service
public class PermissionConfigurationServiceImpl implements PermissionConfigurationService {
    private static final Set<String> MASKS = Set.of("NONE", "PARTIAL_MASK", "FULL_MASK");
    private static final Set<String> ROW_MODES = Set.of("NONE", "ALL", "USER");
    private static final Set<String> ROW_CAPABILITIES = Set.of(
            "PARENT_ALL", "PARENT_USER", "SELF_ALL", "SELF_USER", "CHILD_ALL", "CHILD_USER"
    );
    private static final Set<String> COLUMN_CAPABILITIES = Set.of(
            "TRUSTED_NETWORK", "TIME_RANGE", "DEVICE_TYPE", "BROWSER"
    );
    private final PermissionConfigurationRepository repository;
    private final AbacPackageRepository packageRepository;
    private final ObjectMapper objectMapper;
    private final CasbinPolicyReloader policyReloader;
    private final PermissionRoleRepository roleRepository;
    private final SchemaScanRepository schemaScanRepository;
    private final TenantSensitiveFieldRepository sensitiveFieldRepository;

    /** 创建新版权限配置服务 */
    public PermissionConfigurationServiceImpl(PermissionConfigurationRepository repository,
                                              AbacPackageRepository packageRepository,
                                              ObjectMapper objectMapper,
                                              CasbinPolicyReloader policyReloader,
                                              PermissionRoleRepository roleRepository,
                                              SchemaScanRepository schemaScanRepository,
                                              TenantSensitiveFieldRepository sensitiveFieldRepository) {
        this.repository = repository;
        this.packageRepository = packageRepository;
        this.objectMapper = objectMapper;
        this.policyReloader = policyReloader;
        this.roleRepository = roleRepository;
        this.schemaScanRepository = schemaScanRepository;
        this.sensitiveFieldRepository = sensitiveFieldRepository;
    }

    /** 读取平台规范化业务模型 */
    @Override
    public PermissionModelDocument getModel() {
        List<PermissionConfigurationRepository.FieldRow> fields = repository.findFields();
        Map<String, List<String>> actionCodesByResource = repository.findResourceActions().stream()
                .collect(Collectors.groupingBy(
                        PermissionConfigurationRepository.ResourceActionRow::resourceType,
                        LinkedHashMap::new,
                        Collectors.mapping(PermissionConfigurationRepository.ResourceActionRow::actionCode, Collectors.toList())
                ));
        List<PermissionModelDocument.Resource> resources = repository.findResources().stream()
                .map(resource -> new PermissionModelDocument.Resource(
                        resource.resourceType(), resource.name(), resource.ownerService(), resource.description(),
                        resource.abacProtected(), resource.status(),
                        actionCodesByResource.getOrDefault(resource.resourceType(), List.of())
                ))
                .toList();
        List<PermissionModelDocument.Entity> entities = repository.findEntities().stream().map(entity ->
                new PermissionModelDocument.Entity(entity.id(), entity.resourceType(), entity.ownerService(),
                        entity.schemaName(), entity.tableName(), entity.primaryKeyField(), entity.tenantField(),
                        entity.organizationField(), readList(entity.userFieldsJson()), entity.rowRuleVisible(),
                        entity.columnRuleVisible(), entity.status(),
                        fields.stream().filter(field -> field.entityId() == entity.id()).map(field ->
                                new PermissionModelDocument.Field(field.id(), field.fieldName(), field.dataType(),
                                        field.columnComment(), field.primaryKey(), field.indexed(),
                                        field.defaultMaskStrategy(), field.tenantVisible())).toList())).toList();
        List<PermissionModelDocument.EntityRelation> relations = repository.findEntityRelations().stream()
                .map(relation -> new PermissionModelDocument.EntityRelation(
                        relation.id(), relation.parentTable(), relation.parentField(),
                        relation.childTable(), relation.childField(), relation.status()
                ))
                .toList();
        return new PermissionModelDocument(
                repository.findActions(),
                resources,
                entities,
                relations,
                new PermissionModelDocument.AbacCapabilities(
                        repository.findActiveCapabilities("ROW"),
                        repository.findActiveCapabilities("COLUMN")
                )
        );
    }

    /** 查询平台角色模板 */
    @Override
    public List<PermissionRole> getPlatformRoles() {
        return roleRepository.findPlatformRoles();
    }

    /** 创建一个平台角色模板 */
    @Override
    @Transactional
    public PermissionRole createPlatformRole(CreatePlatformRoleRequest request) {
        String code = request.code().trim().toUpperCase(Locale.ROOT);
        if (roleRepository.countPlatformRoleByCode(code) > 0) {
            throw invalid("ROLE_CODE_EXISTS", "平台角色模板编码已存在");
        }

        PermissionRole role = new PermissionRole(
                0L,
                null,
                code,
                request.name().trim(),
                request.description(),
                "PLATFORM",
                true,
                "ACTIVE",
                0L
        );
        roleRepository.createPlatformRole(role);
        return role;
    }

    /** 编辑平台角色模板的显示信息和状态；编码不可变以确保策略引用稳定。 */
    @Override @Transactional
    public PermissionRole updatePlatformRole(long roleId, UpdatePlatformRoleRequest request) {
        PermissionRole role = roleRepository.findPlatformRoleById(roleId)
                .orElseThrow(() -> invalid("PLATFORM_ROLE_NOT_FOUND", "平台角色模板不存在"));
        if (role.getVersion() != request.version()) {
            throw invalid(
                    "VERSION_CONFLICT",
                    "平台角色模板已被修改，请刷新后重试"
            );
        }
        String status = normalizeStatus(request.status());
        role.setName(request.name().trim());
        role.setDescription(request.description());
        role.setStatus(status);
        if (roleRepository.updatePlatformRole(role, request.version()) != 1) {
            throw invalid("VERSION_CONFLICT", "平台角色模板已被修改，请刷新后重试");
        }
        role.setVersion(role.getVersion() + 1);
        return role;
    }

    /** 原子替换平台业务模型并校验所有交叉引用 */
    @Override
    @Transactional
    public PermissionModelDocument replaceModel(PermissionModelDocument document) {
        validateModel(document);
        // 先将旧配置停用，再按稳定业务键回写，保留租户规则引用的实体和字段主键
        repository.hideFields();
        repository.disableEntities();
        repository.disableEntityRelations();
        repository.disableResources();
        repository.disableActions();
        repository.deleteResourceActions();
        repository.disableCapabilities("ROW");
        repository.disableCapabilities("COLUMN");
        document.actions().forEach(repository::insertAction);
        document.resources().forEach(repository::insertResource);
        for (PermissionModelDocument.Resource resource : document.resources()) {
            String resourceType = normalizeResource(resource.resourceType());
            for (String actionCode : safe(resource.actionCodes())) {
                repository.insertResourceAction(resourceType, normalizeAction(actionCode));
            }
        }
        // 模型是所有租户 RBAC 矩阵的唯一动作目录，移除已取消的历史授权
        repository.deletePermissionsOutsideActiveModel();
        for (PermissionModelDocument.Entity entity : document.entities()) {
            PermissionConfigurationRepository.EntityWrite row =
                    new PermissionConfigurationRepository.EntityWrite();
            row.resourceType = normalizeResource(entity.resourceType());
            row.ownerService = entity.ownerService().trim();
            row.schemaName = entity.schemaName().trim();
            row.tableName = entity.tableName().trim();
            row.primaryKeyField = entity.primaryKeyField().trim();
            row.tenantField = entity.tenantField().trim();
            row.organizationField = blankToNull(entity.organizationField());
            row.userFieldsJson = writeJson(entity.userFields());
            row.rowRuleVisible = entity.rowRuleVisible();
            row.columnRuleVisible = entity.columnRuleVisible();
            row.status = normalizeStatus(entity.status());
            repository.insertEntity(row);
            for (PermissionModelDocument.Field field : safe(entity.fields())) {
                PermissionConfigurationRepository.FieldWrite fieldWrite =
                        new PermissionConfigurationRepository.FieldWrite(
                                row.id,
                                field.fieldName().trim(),
                                field.dataType().trim(),
                                field.columnComment(),
                                field.primaryKey(),
                                field.indexed(),
                                normalizeMask(field.defaultMaskStrategy()),
                                field.tenantVisible()
                        );
                repository.insertField(fieldWrite);
            }
        }
        for (PermissionModelDocument.EntityRelation relation : safe(document.entityRelations())) {
            repository.insertEntityRelation(new PermissionModelDocument.EntityRelation(
                    relation.id(), relation.parentTable().trim(), relation.parentField().trim(),
                    relation.childTable().trim(), relation.childField().trim(), normalizeStatus(relation.status())
            ));
        }
        PermissionModelDocument.AbacCapabilities capabilities = document.abacCapabilities();
        int rowSortOrder = 0;
        for (String capability : safe(capabilities == null ? null : capabilities.rowOptions())) {
            repository.upsertCapability(normalizeCapability(capability, ROW_CAPABILITIES), "ROW", rowSortOrder++);
        }
        int columnSortOrder = 0;
        for (String capability : safe(capabilities == null ? null : capabilities.columnConditions())) {
            repository.upsertCapability(normalizeCapability(capability, COLUMN_CAPABILITIES), "COLUMN", columnSortOrder++);
        }
        policyReloader.reloadAfterCommit();
        return getModel();
    }

    /** 查询当前租户全部用户组织角色绑定 */
    @Override
    public List<RoleBindingResponse> getBindings(long tenantId) {
        return repository.findRoleBindings(tenantId);
    }

    /** 查询当前用户在激活租户内持有的全部角色 */
    @Override
    public List<com.cargo.permission.dto.CurrentUserRoleResponse> getCurrentUserRoles(
            long tenantId,
            long userId
    ) {
        return repository.findCurrentUserRoles(tenantId, userId);
    }

    /** 创建用户组织角色绑定 */
    @Override
    @Transactional
    public RoleBindingResponse createBinding(long tenantId, RoleBindingRequest request) {
        PermissionConfigurationRepository.BindingWrite row = new PermissionConfigurationRepository.BindingWrite();
        row.tenantId = tenantId;
        row.userId = request.userId();
        row.organizationId = request.organizationId();
        row.roleId = request.roleId();
        if (repository.insertRoleBinding(row) != 1) {
            throw invalid("ROLE_NOT_ASSIGNABLE", "角色不存在或不可分配");
        }
        policyReloader.reloadAfterCommit();
        return new RoleBindingResponse(row.id, row.userId, row.organizationId, row.roleId, "ACTIVE");
    }

    /** 删除当前租户角色绑定 */
    @Override
    public void deleteBinding(long tenantId, long bindingId) {
        if (repository.deleteRoleBinding(tenantId, bindingId) != 1) {
            throw invalid("BINDING_NOT_FOUND", "角色绑定不存在");
        }
        policyReloader.reloadAfterCommit();
    }

    /** 查询角色的资源动作权限矩阵 */
    @Override
    public List<PermissionPair> getRolePermissions(long tenantId, long roleId) {
        return repository.findRolePermissions(tenantId, roleId);
    }

    /** 原子覆盖角色的资源动作权限矩阵 */
    @Override
    @Transactional
    public void replaceRolePermissions(long tenantId, long roleId, List<PermissionPair> permissions) {
        repository.deleteRolePermissions(tenantId, roleId);
        for (PermissionPair permission : safe(permissions)) {
            int inserted = repository.insertRolePermission(
                    tenantId,
                    roleId,
                    normalizeResource(permission.resourceType()),
                    normalizeAction(permission.actionCode())
            );
            // 平台目录更新与租户页面保存并发时，已取消动作应自动视为未勾选
            if (inserted == 0) {
                continue;
            }
        }
        policyReloader.reloadAfterCommit();
    }

    /** 查询租户 ABAC 权限包及全部规则 */
    @Override
    public List<AbacPackageDocument> getPackages(long tenantId) {
        return packageRepository.findPackages(tenantId)
                .stream()
                .map(row -> buildPackageDocument(tenantId, row))
                .toList();
    }

    /** 将权限包主记录及其行、列、绑定子记录组装为完整配置文档 */
    private AbacPackageDocument buildPackageDocument(
            long tenantId,
            AbacPackageRepository.PackageRow row
    ) {
        List<AbacPackageDocument.RowRule> rowRules = packageRepository
                .findRows(tenantId, row.id())
                .stream()
                .map(rule -> new AbacPackageDocument.RowRule(
                        rule.entityId(),
                        rule.parentMode(),
                        rule.selfMode(),
                        rule.childMode(),
                        rule.ownershipField()
                ))
                .toList();
        List<AbacPackageDocument.ColumnRule> columnRules = packageRepository
                .findColumns(tenantId, row.id())
                .stream()
                .map(rule -> new AbacPackageDocument.ColumnRule(
                        rule.entityId(),
                        rule.trustedNetworkOnly(),
                        readTimeRanges(rule.timeRangesJson()),
                        rule.pcOnly(),
                        rule.chromiumBrowserOnly()
                ))
                .toList();
        List<AbacPackageDocument.Binding> bindings = packageRepository
                .findBindings(tenantId, row.id())
                .stream()
                .map(binding -> new AbacPackageDocument.Binding(
                        binding.subjectType(),
                        binding.subjectId()
                ))
                .toList();
        return new AbacPackageDocument(
                row.id(),
                row.code(),
                row.name(),
                row.description(),
                row.schemaSnapshotId(),
                row.status(),
                row.version(),
                rowRules,
                columnRules,
                bindings
        );
    }

    /** 创建或更新一个完整 ABAC 权限包 */
    @Override
    @Transactional
    public AbacPackageDocument savePackage(long tenantId, AbacPackageDocument document) {
        validatePackage(document);
        if (schemaScanRepository.countBySnapshotId(document.schemaSnapshotId().trim()) == 0) {
            throw invalid("SCHEMA_SNAPSHOT_NOT_FOUND", "ABAC 权限包必须引用已确认的平台结构快照");
        }
        validateBindingAvailability(tenantId, document.id(), document.bindings());
        AbacPackageRepository.PackageWrite row = new AbacPackageRepository.PackageWrite();
        row.id = document.id();
        row.tenantId = tenantId;
        row.code = document.code().trim();
        row.name = document.name().trim();
        row.description = document.description();
        row.schemaSnapshotId = document.schemaSnapshotId().trim();
        row.status = normalizeStatus(document.status());
        row.version = document.version();

        if (row.id == null) {
            packageRepository.insert(row);
        } else if (packageRepository.update(row) != 1) {
            throw invalid("VERSION_CONFLICT", "权限包已被修改");
        }

        long packageId = row.id;
        replacePackageChildren(tenantId, packageId, document);
        return getPackages(tenantId)
                .stream()
                .filter(item -> item.id().equals(packageId))
                .findFirst()
                .orElseThrow();
    }

    /** 在同一事务内替换权限包的行规则、列规则和主体绑定 */
    private void replacePackageChildren(
            long tenantId,
            long packageId,
            AbacPackageDocument document
    ) {
        packageRepository.deleteRows(tenantId, packageId);
        packageRepository.deleteColumns(tenantId, packageId);
        packageRepository.deleteBindings(tenantId, packageId);

        for (AbacPackageDocument.RowRule rule : safe(document.rowRules())) {
            AbacPackageRepository.RowWrite rowWrite = new AbacPackageRepository.RowWrite(
                    tenantId,
                    packageId,
                    rule.entityId(),
                    normalizeRowMode(rule.parentMode()),
                    normalizeRowMode(rule.selfMode()),
                    normalizeRowMode(rule.childMode()),
                    blankToNull(rule.ownershipField())
            );
            packageRepository.insertRow(rowWrite);
        }
        for (AbacPackageDocument.ColumnRule rule : safe(document.columnRules())) {
            AbacPackageRepository.ColumnWrite columnWrite = new AbacPackageRepository.ColumnWrite(
                    tenantId,
                    packageId,
                    rule.entityId(),
                    rule.trustedNetworkOnly(),
                    writeJson(rule.timeRanges()),
                    rule.pcOnly(),
                    rule.chromiumBrowserOnly()
            );
            packageRepository.insertColumn(columnWrite);
        }
        for (AbacPackageDocument.Binding binding : safe(document.bindings())) {
            AbacPackageRepository.BindingWrite bindingWrite = new AbacPackageRepository.BindingWrite(
                    tenantId,
                    packageId,
                    normalizeSubject(binding.subjectType()),
                    binding.subjectId()
            );
            packageRepository.insertBinding(bindingWrite);
        }
    }

    /** 逻辑删除租户 ABAC 权限包并释放其绑定对象。 */
    @Override
    @Transactional
    public void deletePackage(long tenantId, long packageId) {
        if (packageRepository.delete(tenantId, packageId) != 1) {
            throw invalid("PACKAGE_NOT_FOUND", "权限包不存在");
        }
        packageRepository.deleteBindings(tenantId, packageId);
    }

    /** 读取租户自己的最新敏感字段版本，首次读取则复制平台当前默认值到响应但不落库 */
    @Override
    public TenantSensitiveFieldDocument getSensitiveFields(long tenantId) {
        var snapshot = sensitiveFieldRepository.findLatest(tenantId).orElse(null);
        if (snapshot == null) {
            return getLatestPlatformSensitiveFields();
        }
        Map<Long,String> masks = sensitiveFieldRepository.findFields(snapshot.id()).stream()
                .collect(Collectors.toMap(TenantSensitiveFieldRepository.FieldRow::fieldId,
                        TenantSensitiveFieldRepository.FieldRow::maskStrategy));
        return buildSensitiveFields(masks, snapshot.sourceSnapshotId(), snapshot.id(), snapshot.snapshotVersion());
    }

    @Override
    public TenantSensitiveFieldDocument getLatestPlatformSensitiveFields() {
        TenantSensitiveFieldRepository.PlatformSnapshot platformSnapshot = latestPlatformSnapshot();
        String sourceSnapshotId = platformSnapshot.snapshotId();
        PermissionModelDocument model = getModel();
        List<TenantSensitiveFieldDocument.Entity> entities = model.entities().stream()
                .filter(entity -> entity.columnRuleVisible() && "ACTIVE".equals(entity.status()))
                .map(entity -> new TenantSensitiveFieldDocument.Entity(entity.id(), entity.resourceType(), entity.tableName(),
                        entity.fields().stream().filter(PermissionModelDocument.Field::tenantVisible)
                                .map(field -> new TenantSensitiveFieldDocument.Field(field.id(), field.fieldName(), field.defaultMaskStrategy())).toList()))
                .toList();
        return new TenantSensitiveFieldDocument(null, platformSnapshot.snapshotVersion(), sourceSnapshotId, entities);
    }

    /** 拉取新版本实体结构；同一业务建模器版本不能覆盖租户当前配置。 */
    @Override
    public TenantSensitiveFieldDocument pullLatestPlatformSensitiveFields(long tenantId) {
        TenantSensitiveFieldRepository.PlatformSnapshot platformSnapshot = latestPlatformSnapshot();
        TenantSensitiveFieldRepository.SnapshotRow current = sensitiveFieldRepository.findLatest(tenantId)
                .orElse(null);
        if (current != null
                && current.snapshotVersion() == platformSnapshot.snapshotVersion()
                && platformSnapshot.snapshotId().equals(current.sourceSnapshotId())) {
            throw invalid("SENSITIVE_FIELDS_ALREADY_LATEST", "当前已是最新实体结构版本");
        }
        return getLatestPlatformSensitiveFields();
    }

    private TenantSensitiveFieldDocument buildSensitiveFields(Map<Long,String> masks, String sourceSnapshotId,
                                                               long snapshotId, int snapshotVersion) {
        PermissionModelDocument model = getModel();
        List<TenantSensitiveFieldDocument.Entity> entities = model.entities().stream()
                .filter(entity -> entity.columnRuleVisible() && "ACTIVE".equals(entity.status()))
                .map(entity -> new TenantSensitiveFieldDocument.Entity(entity.id(),entity.resourceType(),entity.tableName(),
                        entity.fields().stream().filter(PermissionModelDocument.Field::tenantVisible)
                                .map(field -> new TenantSensitiveFieldDocument.Field(field.id(),field.fieldName(),
                                        masks.getOrDefault(field.id(),field.defaultMaskStrategy()))).toList()))
                .toList();
        return new TenantSensitiveFieldDocument(snapshotId, snapshotVersion, sourceSnapshotId, entities);
    }

    /** 保存租户当前业务建模器版本的敏感字段配置，不保留历史副本。 */
    @Override
    @Transactional
    public TenantSensitiveFieldDocument saveSensitiveFields(long tenantId,long userId,
                                                              TenantSensitiveFieldDocument document) {
        TenantSensitiveFieldRepository.PlatformSnapshot platformSnapshot = latestPlatformSnapshot();
        if (!platformSnapshot.snapshotId().equals(document.sourceSnapshotId().trim())
                || platformSnapshot.snapshotVersion() != document.version()) {
            throw invalid("SENSITIVE_FIELDS_VERSION_OUTDATED", "业务建模器实体结构已更新，请先拉取最新实体结构");
        }
        TenantSensitiveFieldRepository.SnapshotRow current = sensitiveFieldRepository.findLatest(tenantId)
                .orElse(null);
        TenantSensitiveFieldRepository.SnapshotWrite snapshot = new TenantSensitiveFieldRepository.SnapshotWrite();
        if (current != null
                && (current.snapshotVersion() != platformSnapshot.snapshotVersion()
                || !platformSnapshot.snapshotId().equals(current.sourceSnapshotId()))) {
            sensitiveFieldRepository.deleteSnapshotByTenant(tenantId);
            current = null;
        }
        if (current == null) {
            snapshot.tenantId=tenantId;
            snapshot.snapshotVersion=platformSnapshot.snapshotVersion();
            snapshot.sourceSnapshotId=platformSnapshot.snapshotId();
            snapshot.createdBy=userId;
            sensitiveFieldRepository.insertSnapshot(snapshot);
        } else {
            snapshot.id=current.id();
            sensitiveFieldRepository.deleteFields(snapshot.id);
        }
        Set<Long> submittedFields = new HashSet<>();
        for (TenantSensitiveFieldDocument.Entity entity : safe(document.entities())) {
            for (TenantSensitiveFieldDocument.Field field : safe(entity.fields())) {
                if (!submittedFields.add(field.fieldId())
                        || sensitiveFieldRepository.countVisibleField(entity.entityId(),field.fieldId()) != 1) {
                    throw invalid("INVALID_SENSITIVE_FIELD","敏感字段不存在、不可配置或重复提交");
                }
                sensitiveFieldRepository.insertField(new TenantSensitiveFieldRepository.FieldWrite(
                        snapshot.id,entity.entityId(),field.fieldId(),normalizeMask(field.maskStrategy())));
            }
        }
        return getSensitiveFields(tenantId);
    }

    /** 读取当前业务建模器已确认的版本；不存在版本时阻断租户配置。 */
    private TenantSensitiveFieldRepository.PlatformSnapshot latestPlatformSnapshot() {
        return sensitiveFieldRepository.findLatestPlatformSnapshot()
                .orElseThrow(() -> invalid("SCHEMA_SNAPSHOT_NOT_FOUND", "尚未发布业务建模器实体结构"));
    }

    /** 按用户优先、最近组织其次的固定规则解析运行时 ABAC */
    @Override public AbacResolveResponse resolve(AbacResolveRequest request) {
        String resourceType=normalizeResource(request.resourceType());
        // 资源停用或未启用 ABAC 时，保留配置但不施加行级或字段级控制
        if(repository.countAbacEnabledResource(resourceType)==0) {
            return emptyResolve("ABAC_NOT_ENABLED", true, null);
        }
        // 权限包选择始终以当前用户及其组织祖先为起点。即使租户管理员跳过行级
        // 范围限制，也仍要使用最近权限包的列级环境规则和敏感字段配置。
        Long packageId = resolveNearestPackage(request);

        // 租户超级管理员拥有当前租户完整的数据管理范围，但不是敏感字段的免遮蔽
        // 白名单；若存在最近权限包，继续返回其列级脱敏指令。
        if (repository.countTenantAdministrator(request.tenantId(), request.userId()) > 0) {
            List<AbacResolveResponse.FieldMask> masks = packageId == null
                    ? List.of()
                    : repository.findResolvedColumns(request.tenantId(), packageId, resourceType).stream()
                    .map(column -> new AbacResolveResponse.FieldMask(
                            column.fieldName(), effectiveMask(column, request)))
                    .toList();
            return new AbacResolveResponse(
                    true,
                    "TENANT_SUPER_ADMIN",
                    packageId,
                    null,
                    null,
                    "MULTI_DIRECTION",
                    "ALL",
                    "ALL",
                    "ALL",
                    null,
                    new ArrayList<>(safe(request.tenantOrganizationIds())),
                    List.of(),
                    masks,
                    null
            );
        }
        if(packageId==null) return emptyResolve("ABAC_PACKAGE_NOT_FOUND", false, null);
        var row=repository.findResolvedRow(request.tenantId(),packageId,resourceType).orElse(null);
        if(row==null) return emptyResolve("ABAC_ROW_RULE_NOT_FOUND", false, packageId);
        // 站在数据行角度反推当前用户可见的数据组织：
        // 数据行允许其子组织用户查看时，当前用户可读取本组织及祖先组织的数据；
        // 数据行允许父组织查看时，当前用户可额外读取后代组织的数据
        AbacOrganizationScopeResolver.Scope organizationScope = AbacOrganizationScopeResolver.resolve(
                request.organizationId(), safe(request.ancestorOrganizationIds()),
                safe(request.descendantOrganizationIds()), row.parentMode(), row.selfMode(), row.childMode());
        List<AbacResolveResponse.FieldMask> masks=repository.findResolvedColumns(request.tenantId(),packageId,resourceType).stream()
                .map(column -> new AbacResolveResponse.FieldMask(column.fieldName(),effectiveMask(column,request))).toList();
        AbacResolveResponse.ParentRelation parentRelation = row.parentTable() == null ? null
                : new AbacResolveResponse.ParentRelation(
                        row.parentTable(), row.parentField(), row.childTable(), row.childField()
                );
        String scopeField = blankToNull(row.ownershipField());
        String tenantField = row.tenantField();
        String organizationField = row.organizationField();
        String userField = hasUserMode(row.parentMode(), row.selfMode(), row.childMode()) ? scopeField : null;
        return new AbacResolveResponse(
                true,
                "ALLOWED",
                packageId,
                tenantField,
                organizationField,
                "MULTI_DIRECTION",
                row.parentMode(),
                row.selfMode(),
                row.childMode(),
                userField,
                organizationScope.organizationIds(),
                organizationScope.userRestrictedOrganizationIds(),
                masks,
                parentRelation
        );
    }

    /** 校验平台模型的唯一性和交叉引用 */
    private void validateModel(PermissionModelDocument document) {
        if (document.abacCapabilities() == null) {
            throw invalid("ABAC_CAPABILITIES_REQUIRED", "ABAC 控制组件配置不能为空");
        }
        Set<String> rowCapabilities = new HashSet<>();
        for (String capability : safe(document.abacCapabilities().rowOptions())) {
            String normalized = normalizeCapability(capability, ROW_CAPABILITIES);
            if (!rowCapabilities.add(normalized)) {
                throw invalid("DUPLICATE_ABAC_CAPABILITY", "ABAC 行级组件不能重复");
            }
        }
        Set<String> columnCapabilities = new HashSet<>();
        for (String capability : safe(document.abacCapabilities().columnConditions())) {
            String normalized = normalizeCapability(capability, COLUMN_CAPABILITIES);
            if (!columnCapabilities.add(normalized)) {
                throw invalid("DUPLICATE_ABAC_CAPABILITY", "ABAC 列级组件不能重复");
            }
        }
        validateActionsAndResources(document);
        validateEntityControlFields(document);

        Set<String> children = new HashSet<>();
        for (var relation : safe(document.entityRelations())) {
            if (relation.parentTable().equals(relation.childTable())) {
                throw invalid("INVALID_ABAC_RELATION", "父表与子表不能相同");
            }
            if (!children.add(relation.childTable())) {
                throw invalid("DUPLICATE_ABAC_CHILD", "同一子表只能配置一个直接父表");
            }
            if (relation.parentField().isBlank() || relation.childField().isBlank()) {
                throw invalid("INVALID_ABAC_RELATION_FIELD", "父子表关联键不能为空");
            }
        }
    }

    /** 校验动作、资源及资源动作关联的唯一性和引用完整性 */
    private void validateActionsAndResources(PermissionModelDocument document) {
        Set<String> actions = new HashSet<>();
        for (var action : safe(document.actions())) {
            String actionCode = normalizeAction(action.actionCode());
            if (!actions.add(actionCode)) {
                throw invalid("DUPLICATE_ACTION", "动作编码重复");
            }
        }

        Set<String> resources = new HashSet<>();
        for (var resource : safe(document.resources())) {
            String resourceType = normalizeResource(resource.resourceType());
            if (!resources.add(resourceType)) {
                throw invalid("DUPLICATE_RESOURCE", "资源编码重复");
            }

            Set<String> resourceActions = new HashSet<>();
            for (String actionCode : safe(resource.actionCodes())) {
                String normalizedAction = normalizeAction(actionCode);
                if (!actions.contains(normalizedAction)) {
                    throw invalid("INVALID_RESOURCE_ACTION", "资源关联了未登记动作");
                }
                if (!resourceActions.add(normalizedAction)) {
                    throw invalid("DUPLICATE_RESOURCE_ACTION", "同一资源不能重复关联动作");
                }
            }
        }
    }

    /** 确保 ABAC 租户、组织和用户控制字段都来自实体实际扫描字段 */
    private void validateEntityControlFields(PermissionModelDocument document) {
        for (var entity : safe(document.entities())) {
            Set<String> fieldNames = new HashSet<>();
            for (var field : safe(entity.fields())) {
                fieldNames.add(field.fieldName());
            }

            boolean tenantFieldExists = fieldNames.contains(entity.tenantField());
            boolean primaryKeyExists = fieldNames.contains(entity.primaryKeyField());
            boolean organizationFieldExists = entity.organizationField() == null
                    || entity.organizationField().isBlank()
                    || fieldNames.contains(entity.organizationField());
            boolean userFieldsExist = fieldNames.containsAll(safe(entity.userFields()));
            if (!tenantFieldExists
                    || !primaryKeyExists
                    || !organizationFieldExists
                    || !userFieldsExist) {
                throw invalid("INVALID_ABAC_FIELD", "ABAC 控制字段必须来自扫描字段");
            }
        }
    }

    /** 校验 ABAC 权限包枚举值 */
    private void validatePackage(AbacPackageDocument document) {
        Set<String> activeRowCapabilities = new HashSet<>(repository.findActiveCapabilities("ROW"));
        Set<Long> rowEntityIds = new HashSet<>();
        for (var rule : safe(document.rowRules())) {
            if (!rowEntityIds.add(rule.entityId())) {
                throw invalid("DUPLICATE_ABAC_ROW_RULE", "同一张表不能重复配置行级规则");
            }
            String parentMode = normalizeRowMode(rule.parentMode());
            String selfMode = normalizeRowMode(rule.selfMode());
            String childMode = normalizeRowMode(rule.childMode());
            if ("NONE".equals(parentMode) && "NONE".equals(selfMode) && "NONE".equals(childMode)) {
                throw invalid("EMPTY_ABAC_ROW_RULE", "行级规则至少启用一个组织方向");
            }
            validateExposedMode(activeRowCapabilities, "PARENT", parentMode);
            validateExposedMode(activeRowCapabilities, "SELF", selfMode);
            validateExposedMode(activeRowCapabilities, "CHILD", childMode);
            String ownershipField = blankToNull(rule.ownershipField());
            if (hasUserMode(parentMode, selfMode, childMode)) {
                if (ownershipField == null) {
                    throw invalid("OWNERSHIP_FIELD_REQUIRED", "用户级行规则必须选择权限归属字段");
                }
                if (repository.countUserOwnershipField(rule.entityId(), ownershipField) != 1) {
                    throw invalid("INVALID_USER_OWNERSHIP_FIELD","用户级规则必须选择业务建模器登记的关联用户字段");
                }
            } else if (repository.countOrganizationOwnershipField(rule.entityId(), repository.findEntityOrganizationField(rule.entityId())) != 1) {
                throw invalid("INVALID_ORGANIZATION_OWNERSHIP_FIELD","组织级规则要求业务建模器登记组织字段");
            }
        }
        Set<Long> requiredRowEntityIds = new HashSet<>(repository.findRowVisibleEntityIds());
        if (!rowEntityIds.equals(requiredRowEntityIds)) {
            throw invalid(
                    "INCOMPLETE_ABAC_ROW_RULES",
                    "权限包必须为业务建模器开放的每张表配置行级规则"
            );
        }

        Set<Long> columnEntityIds = new HashSet<>();
        for (var rule : safe(document.columnRules())) {
            if (!columnEntityIds.add(rule.entityId())) {
                throw invalid("DUPLICATE_ABAC_COLUMN_RULE", "同一张表不能重复配置列级条件");
            }
            for (var range : safe(rule.timeRanges())) {
                parseTime(range.start());
                parseTime(range.end());
            }
        }
    }

    /** 以当前组织优先、祖先组织由近到远的顺序生成权限包查找路径 */
    private List<Long> orderedOrganizations(AbacResolveRequest request) {
        List<Long> result = new ArrayList<>();
        result.add(request.organizationId());
        for (Long organizationId : safe(request.ancestorOrganizationIds())) {
            if (!result.contains(organizationId)) {
                result.add(organizationId);
            }
        }
        return result;
    }

    /** 按用户直接绑定、当前组织、祖先组织的优先级选择一个最近 ABAC 权限包。 */
    private Long resolveNearestPackage(AbacResolveRequest request) {
        Long packageId = repository.findUserPackage(request.tenantId(), request.userId()).orElse(null);
        if (packageId != null) {
            return packageId;
        }
        for (Long organizationId : orderedOrganizations(request)) {
            packageId = repository.findOrganizationPackage(request.tenantId(), organizationId).orElse(null);
            if (packageId != null) {
                return packageId;
            }
        }
        return null;
    }

    /** 校验每个用户或组织只能归属一个有效 ABAC 权限包。 */
    private void validateBindingAvailability(
            long tenantId,
            Long currentPackageId,
            List<AbacPackageDocument.Binding> bindings
    ) {
        Set<String> submittedSubjects = new HashSet<>();
        for (AbacPackageDocument.Binding binding : safe(bindings)) {
            String subjectType = normalizeSubject(binding.subjectType());
            if (binding.subjectId() == null || binding.subjectId() <= 0) {
                throw invalid("INVALID_ABAC_BINDING", "包绑定对象不合法");
            }
            String subjectKey = subjectType + ":" + binding.subjectId();
            if (!submittedSubjects.add(subjectKey)) {
                throw invalid("DUPLICATE_ABAC_BINDING", "同一用户或组织不能重复绑定当前权限包");
            }

            AbacPackageRepository.BindingOwner owner = packageRepository.findOtherBindingOwner(
                    tenantId,
                    subjectType,
                    binding.subjectId(),
                    currentPackageId
            );
            if (owner != null) {
                String subjectName = "ORGANIZATION".equals(subjectType) ? "组织" : "用户";
                throw invalid(
                        "ABAC_BINDING_CONFLICT",
                        subjectName + "已绑定权限包：" + owner.packageName()
                );
            }
        }
    }
    /**
     * 根据列级放行条件计算实际遮蔽策略
     *
     * 未配置放行条件时保留敏感字段默认策略；配置了任一条件时，
     * 所有条件满足即放行明文，任一条件不满足则执行全部遮蔽
     */
    private String effectiveMask(
            PermissionConfigurationRepository.ResolvedColumn column,
            AbacResolveRequest request
    ) {
        List<AbacPackageDocument.TimeRange> ranges = readTimeRanges(column.timeRangesJson());
        boolean hasReleaseCondition = column.trustedNetworkOnly()
                || column.pcOnly()
                || column.chromiumBrowserOnly()
                || !ranges.isEmpty();

        if (!hasReleaseCondition) {
            return column.maskStrategy();
        }
        if (column.trustedNetworkOnly() && !request.trustedNetwork()) {
            return "FULL_MASK";
        }
        if (column.pcOnly() && !"PC".equalsIgnoreCase(request.deviceType())) {
            return "FULL_MASK";
        }
        if (column.chromiumBrowserOnly()
                && !Set.of("EDGE", "CHROME").contains(normalizeContext(request.browser()))) {
            return "FULL_MASK";
        }
        if (!ranges.isEmpty()) {
            try {
                LocalTime current = BusinessTime.currentTime();
                boolean inReleasedTimeRange = ranges.stream().anyMatch(
                        range -> inRange(current, parseTime(range.start()), parseTime(range.end()))
                );
                if (!inReleasedTimeRange) {
                    return "FULL_MASK";
                }
            } catch (RuntimeException exception) {
                // 配置损坏时采用默认拒绝策略，不能因时间段解析失败泄露敏感字段
                return "FULL_MASK";
            }
        }
        return "NONE";
    }

    /** 判断当前北京时间是否位于配置时间段，支持跨午夜区间 */
    private boolean inRange(LocalTime current, LocalTime start, LocalTime end) {
        boolean crossesMidnight = start.isAfter(end);
        if (crossesMidnight) {
            return !current.isBefore(start) || !current.isAfter(end);
        }
        return !current.isBefore(start) && !current.isAfter(end);
    }

    /** 将配置中的 ISO 本地时间文本解析为时间对象 */
    private LocalTime parseTime(String value) {
        return LocalTime.parse(value);
    }

    /** 将可空环境分类值转换为大写稳定编码 */
    private String normalizeContext(String value) {
        return value == null ? "" : value.trim().toUpperCase(Locale.ROOT);
    }

    /** 将动作编码标准化为业务建模器采用的大写格式 */
    private String normalizeAction(String value) {
        return value.trim().toUpperCase(Locale.ROOT);
    }

    /** 将资源编码标准化为业务建模器采用的小写格式 */
    private String normalizeResource(String value) {
        return value.trim().toLowerCase(Locale.ROOT);
    }

    /** 校验并标准化模型状态 */
    private String normalizeStatus(String value) {
        String normalized = value.trim().toUpperCase(Locale.ROOT);
        if (!Set.of("ACTIVE", "DISABLED").contains(normalized)) {
            throw invalid("INVALID_STATUS", "状态值无效");
        }
        return normalized;
    }

    /** 校验并标准化字段遮蔽策略 */
    private String normalizeMask(String value) {
        String normalized = value.trim().toUpperCase(Locale.ROOT);
        if (!MASKS.contains(normalized)) {
            throw invalid("INVALID_MASK", "脱敏策略无效");
        }
        return normalized;
    }

    /** 校验并标准化 ABAC 行级可见模式 */
    private String normalizeRowMode(String value) {
        String normalized = value.trim().toUpperCase(Locale.ROOT);
        if (!ROW_MODES.contains(normalized)) {
            throw invalid("INVALID_SCOPE", "行级范围无效");
        }
        return normalized;
    }

    /** 判断父层、本层或子层规则中是否存在用户字段匹配模式 */
    private boolean hasUserMode(String... modes) {
        for (String mode : modes) {
            if ("USER".equals(mode)) {
                return true;
            }
        }
        return false;
    }

    /** 校验 ABAC 控制组件是否属于平台允许集合 */
    private String normalizeCapability(String value, Set<String> allowed) {
        String normalized = value.trim().toUpperCase(Locale.ROOT);
        if (!allowed.contains(normalized)) {
            throw invalid("INVALID_ABAC_CAPABILITY", "ABAC 组件编码无效");
        }
        return normalized;
    }

    /** 确保租户规则只使用业务建模器已开放的行级组件 */
    private void validateExposedMode(
            Set<String> activeCapabilities,
            String direction,
            String mode
    ) {
        if ("NONE".equals(mode)) {
            return;
        }
        String capabilityCode = direction + "_" + mode;
        if (!activeCapabilities.contains(capabilityCode)) {
            throw invalid(
                    "ABAC_CAPABILITY_NOT_EXPOSED",
                    "行级规则使用了业务建模器未开放的组件"
            );
        }
    }

    /** 构建没有行级范围和列级遮蔽指令的统一解析结果 */
    private AbacResolveResponse emptyResolve(
            String reason,
            boolean allowed,
            Long packageId
    ) {
        return new AbacResolveResponse(
                allowed,
                reason,
                packageId,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                List.of(),
                List.of(),
                List.of(),
                null
        );
    }

    /** 校验并标准化权限包绑定主体类型 */
    private String normalizeSubject(String value) {
        String normalized = value.trim().toUpperCase(Locale.ROOT);
        if (!Set.of("USER", "ORGANIZATION").contains(normalized)) {
            throw invalid("INVALID_SUBJECT", "绑定主体无效");
        }
        return normalized;
    }

    /** 将空白文本转换为 null，非空文本去除首尾空白 */
    private String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    /** 将可空集合转换为空集合，简化配置文档遍历 */
    private <T> List<T> safe(List<T> value) {
        return value == null ? List.of() : value;
    }

    /** 将结构化配置序列化为数据库 JSON 文本 */
    private String writeJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value == null ? List.of() : value);
        } catch (JsonProcessingException exception) {
            throw invalid("INVALID_JSON", "配置无法序列化");
        }
    }

    /** 从数据库 JSON 文本读取字符串列表 */
    private List<String> readList(String json) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            return objectMapper.readValue(json, new TypeReference<>() { });
        } catch (JsonProcessingException exception) {
            throw invalid("CORRUPTED_CONFIG", "配置数据损坏");
        }
    }

    /** 从数据库 JSON 文本读取列级放行时间段 */
    private List<AbacPackageDocument.TimeRange> readTimeRanges(String json) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            return objectMapper.readValue(json, new TypeReference<>() { });
        } catch (JsonProcessingException exception) {
            throw invalid("CORRUPTED_CONFIG", "时间段配置损坏");
        }
    }

    /** 构建权限配置输入错误 */
    private BusinessException invalid(String code, String message) {
        return new BusinessException(code, message, HttpStatus.BAD_REQUEST);
    }
}
