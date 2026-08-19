package com.cargo.permission.repository;

import java.util.List;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

/** Agent 权限行为执行日志和影响人数查询边界。 */
@Mapper
public interface AgentPolicyExecutionRepository {

    /** 查询某角色当前影响的有效用户数。 */
    @Select("""
            SELECT COUNT(DISTINCT user_id)
            FROM tenant_role_binding
            WHERE tenant_id=#{tenantId} AND role_id=#{roleId} AND status='ACTIVE'
            """)
    int countAffectedUsers(@Param("tenantId") long tenantId, @Param("roleId") long roleId);

    /** 返回受目标角色影响的用户 ID，用于生成验证样本。 */
    @Select("""
            SELECT DISTINCT user_id
            FROM tenant_role_binding
            WHERE tenant_id=#{tenantId} AND role_id=#{roleId} AND status='ACTIVE'
            ORDER BY user_id LIMIT 200
            """)
    List<Long> findAffectedUsers(@Param("tenantId") long tenantId, @Param("roleId") long roleId);

    /** 判断用户是否还通过目标角色之外的其他有效角色持有指定权限。 */
    @Select("""
            SELECT COUNT(*)
            FROM tenant_role_binding binding
            JOIN role_permission permission
              ON permission.tenant_id=binding.tenant_id AND permission.role_id=binding.role_id
            WHERE binding.tenant_id=#{tenantId} AND binding.user_id=#{userId}
              AND binding.status='ACTIVE' AND binding.role_id<>#{excludedRoleId}
              AND permission.resource_type=#{resourceType} AND permission.action_code=#{actionCode}
            """)
    int countPermissionFromOtherRoles(
            @Param("tenantId") long tenantId,
            @Param("userId") long userId,
            @Param("excludedRoleId") long excludedRoleId,
            @Param("resourceType") String resourceType,
            @Param("actionCode") String actionCode
    );

    /** 校验角色可以在当前租户维护权限矩阵。 */
    @Select("""
            SELECT COUNT(*) FROM role
            WHERE id=#{roleId} AND status='ACTIVE' AND deleted_at IS NULL
              AND (tenant_id=#{tenantId} OR scope_level='PLATFORM')
            """)
    int countAssignableRole(@Param("tenantId") long tenantId, @Param("roleId") long roleId);

    /** 判断同一幂等行为是否已经执行成功。 */
    @Select("""
            SELECT COUNT(*) FROM permission_agent_execution_journal
            WHERE tenant_id=#{tenantId} AND run_id=#{runId}
              AND behavior_id=#{behaviorId} AND status='APPLIED'
            """)
    int countApplied(
            @Param("tenantId") long tenantId,
            @Param("runId") String runId,
            @Param("behaviorId") String behaviorId
    );

    /** 在执行副作用前记录服务端生成的逆操作。 */
    @Insert("""
            INSERT INTO permission_agent_execution_journal(
              run_id,tenant_id,actor_user_id,behavior_id,sequence_no,operation,
              request_json,inverse_json,status
            ) VALUES(
              #{runId},#{tenantId},#{actorUserId},#{behaviorId},#{sequenceNo},#{operation},
              #{requestJson},#{inverseJson},'PREPARED'
            )
            """)
    void insertPrepared(JournalWrite write);

    /** 标记一个行为已经完成。 */
    @Update("""
            UPDATE permission_agent_execution_journal
            SET status='APPLIED',response_json=#{responseJson}
            WHERE tenant_id=#{tenantId} AND run_id=#{runId} AND behavior_id=#{behaviorId}
            """)
    void markApplied(
            @Param("tenantId") long tenantId,
            @Param("runId") String runId,
            @Param("behaviorId") String behaviorId,
            @Param("responseJson") String responseJson
    );

    /** 按执行顺序逆序读取尚未回滚的行为。 */
    @Select("""
            SELECT id,behavior_id behaviorId,inverse_json inverseJson
            FROM permission_agent_execution_journal
            WHERE tenant_id=#{tenantId} AND run_id=#{runId} AND status='APPLIED'
            ORDER BY sequence_no DESC,id DESC
            """)
    List<JournalRow> findAppliedReverse(
            @Param("tenantId") long tenantId,
            @Param("runId") String runId
    );

    /** 标记一个逆操作已经完成，重复回滚时不会再次执行。 */
    @Update("UPDATE permission_agent_execution_journal SET status='ROLLED_BACK' WHERE id=#{id}")
    void markRolledBack(@Param("id") long id);

    /** 待持久化行为日志对象。 */
    class JournalWrite {
        public String runId;
        public long tenantId;
        public long actorUserId;
        public String behaviorId;
        public int sequenceNo;
        public String operation;
        public String requestJson;
        public String inverseJson;
    }

    /** 已执行行为的逆操作快照。 */
    record JournalRow(long id, String behaviorId, String inverseJson) { }
}
