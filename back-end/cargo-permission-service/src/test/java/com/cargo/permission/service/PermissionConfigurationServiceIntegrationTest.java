package com.cargo.permission.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.cargo.permission.dto.PermissionModelDocument;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
class PermissionConfigurationServiceIntegrationTest {
    @Autowired
    private PermissionConfigurationService service;
    @Autowired
    private RoleService roleService;
    @Autowired
    private SchemaScanService schemaScanService;

    @Test
    void loadsCurrentPermissionModel() {
        PermissionModelDocument model = service.getModel();

        assertThat(model.actions()).isNotNull();
        assertThat(model.resources()).isNotNull();
        assertThat(model.entities()).isNotNull();
        assertThat(roleService.getRoles(1L)).isNotNull();
        assertThat(service.getBindings(1L)).isNotNull();
        assertThat(service.getPackages(1L)).isNotNull();
        assertThat(schemaScanService.listSnapshots(50, null)).isNotNull();
    }
}
