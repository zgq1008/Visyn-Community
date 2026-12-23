package com.telus.visyn.manager.sharding;

import com.baomidou.mybatisplus.autoconfigure.MybatisPlusAutoConfiguration;
import com.telus.visyn.config.MybatisPlusConfig;
import com.zaxxer.hikari.HikariDataSource;
import org.apache.shardingsphere.driver.jdbc.core.connection.ShardingSphereConnection;
import org.apache.shardingsphere.sharding.rule.ShardingRule;
import org.junit.jupiter.api.Test;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Import;

import java.sql.Connection;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 显式执行：mvn -Dtest=DynamicShardingManagerIT test。
 * 使用 sharding.yaml 指向的 MySQL，只读业务表并刷新进程内规则，不创建表或写入数据。
 * 仅启动数据库相关组件，不需要 Google Vision、COS 或 Redis 凭证。
 */
class DynamicShardingManagerIT {

    @Test
    void startupQueriesAndRepeatedRuleRefreshShouldSucceedWithoutLeakingConnections() throws Exception {
        SpringApplication application = new SpringApplication(DatabaseTestConfiguration.class);
        application.setWebApplicationType(WebApplicationType.NONE);
        try (var context = application.run()) {
            // SpringApplication.run 已执行真实 SpaceMapper 查询与 ApplicationRunner 初始化。
            HikariDataSource dataSource = context.getBean(HikariDataSource.class);
            DynamicShardingManager manager = context.getBean(DynamicShardingManager.class);
            for (int iteration = 0; iteration < 3; iteration++) {
                manager.run(new DefaultApplicationArguments());
                try (Connection connection = dataSource.getConnection()) {
                    for (String table : List.of("space", "user", "space_user", "picture")) {
                        try (var statement = connection.prepareStatement(
                                "SELECT id FROM `" + table + "` WHERE 1 = 0");
                             var result = statement.executeQuery()) {
                            assertFalse(result.next());
                        }
                    }
                    var database = connection.unwrap(ShardingSphereConnection.class)
                            .getContextManager().getDatabase("logic_db");
                    var rule = database.getRuleMetaData().findSingleRule(ShardingRule.class).orElseThrow();
                    var nodes = rule.getShardingTable("picture").getActualDataNodes();
                    assertFalse(nodes.isEmpty());
                    assertTrue(nodes.stream().allMatch(node -> "Visyn".equals(node.getDataSourceName())));
                    assertTrue(nodes.stream().anyMatch(node -> "picture".equals(node.getTableName())));
                }
                assertEquals(0, dataSource.getHikariPoolMXBean().getActiveConnections(),
                        "动态规则刷新不能遗留借出的连接");
            }
        }
    }

    @TestConfiguration(proxyBeanMethods = false)
    @ImportAutoConfiguration({DataSourceAutoConfiguration.class, MybatisPlusAutoConfiguration.class})
    @Import({MybatisPlusConfig.class, DynamicShardingManager.class})
    static class DatabaseTestConfiguration {
    }
}
