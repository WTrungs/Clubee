package com.clubee.server.modules.recruitment;

import static org.assertj.core.api.Assertions.assertThat;

import com.clubee.server.TestcontainersConfig;
import java.util.UUID;
import javax.sql.DataSource;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

@SpringBootTest
@Import(TestcontainersConfig.class)
class RecruitmentMigrationIT {
    @Autowired DataSource dataSource;

    @Test
    void upgradesExistingClubWithConflictingNamesWithoutFabricatingApplications() {
        var schema = "rec" + UUID.randomUUID().toString().replace("-", "");
        Flyway.configure().dataSource(dataSource).schemas(schema).defaultSchema(schema).target("53").load().migrate();
        var jdbc = new JdbcTemplate(dataSource);
        var club = UUID.randomUUID();
        jdbc.update("""
            insert into %s.club (id, name, short_name, field, description, founded_on, rules,
                collects_student_id, status, search_name, search_directory, created_at, updated_at, version)
            values (?, 'CLB mẫu', 'MAU', 'Học thuật', 'Dữ liệu mẫu', current_date, '', false,
                'ACTIVE', 'clb mau', 'clb mau', now(), now(), 0)
            """.formatted(schema), club);
        for (String name : new String[] {"Giám khảo", "Giám khảo (1)"}) {
            jdbc.update("""
                insert into %s.org_club_role (id, club_id, template_key, name, role_level, scope_type,
                    color, created_at, updated_at, version, configuration_revision)
                values (?, ?, null, ?, 5, 'CLUB', 'violet', now(), now(), 0, 0)
                """.formatted(schema), UUID.randomUUID(), club, name);
        }
        Flyway.configure().dataSource(dataSource).schemas(schema).defaultSchema(schema).target("54").load().migrate();
        var role = jdbc.queryForMap("select id, name, role_level, scope_type from " + schema + ".org_club_role where club_id = ? and template_key = 'JUDGE'", club);
        assertThat(role).containsEntry("name", "Giám khảo (2)").containsEntry("role_level", 5).containsEntry("scope_type", "RECRUITMENT");
        assertThat(jdbc.queryForList("select permission_code from " + schema + ".org_role_permission where role_id = ?", String.class, role.get("id")))
            .containsExactly("REC-01");
        assertThat(jdbc.queryForObject("select count(*) from information_schema.tables where table_schema = ? and table_name = 'recruitment_application'", Integer.class, schema))
            .isZero();
        assertThat(jdbc.queryForObject("select count(*) from " + schema + ".recruitment", Integer.class)).isZero();
    }
}
