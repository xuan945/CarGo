package com.cargo.auth.repository;

import com.cargo.auth.entity.ExternalCustomerAccount;
import java.util.Optional;
import org.apache.ibatis.annotations.Arg;
import org.apache.ibatis.annotations.ConstructorArgs;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/** 外部交易用户账号表访问 */
@Mapper
public interface ExternalCustomerAccountRepository {
    @Insert("INSERT INTO external_customer_account(username,mobile,password_hash,status) VALUES(#{username},#{mobile},#{passwordHash},#{status})")
    @Options(useGeneratedKeys=true,keyProperty="id")
    int create(ExternalCustomerAccount account);

    @Select("SELECT id,username,mobile,password_hash,status,token_version FROM external_customer_account WHERE (username=#{account} OR mobile=#{account}) LIMIT 1")
    @ConstructorArgs({@Arg(column="id",javaType=Long.class),@Arg(column="username",javaType=String.class),
            @Arg(column="mobile",javaType=String.class),@Arg(column="password_hash",javaType=String.class),
            @Arg(column="status",javaType=String.class),@Arg(column="token_version",javaType=long.class)})
    Optional<ExternalCustomerAccount> findByLogin(@Param("account") String account);
}
