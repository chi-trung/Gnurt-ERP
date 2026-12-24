package com.gnurt.erp.modules.identity.infrastructure;

import com.gnurt.erp.modules.identity.domain.Role;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface RoleRepository extends JpaRepository<Role, UUID> {

    Optional<Role> findByCode(String code);

    boolean existsByCode(String code);

    @EntityGraph(attributePaths = "permissions")
    List<Role> findAllByOrderByCodeAsc();

    @EntityGraph(attributePaths = "permissions")
    @Query("select r from Role r where r.id = :id")
    Optional<Role> findWithPermissionsById(@Param("id") UUID id);

    @EntityGraph(attributePaths = "permissions")
    @Query("select r from Role r where r.code = :code")
    Optional<Role> findWithPermissionsByCode(@Param("code") String code);

    @EntityGraph(attributePaths = "permissions")
    @Query("select r from Role r where r.code in :codes")
    List<Role> findAllWithPermissionsByCodeIn(@Param("codes") Collection<String> codes);

    @Query("select count(u) from User u join u.roles r where r.id = :roleId")
    long countUsersByRoleId(@Param("roleId") UUID roleId);
}
