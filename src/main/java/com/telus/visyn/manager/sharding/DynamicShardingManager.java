package com.telus.visyn.manager.sharding;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.spring.toolkit.SqlRunner;
import com.telus.visyn.mapper.SpaceMapper;
import com.telus.visyn.model.entity.Space;
import com.telus.visyn.model.enums.SpaceLevelEnum;
import com.telus.visyn.model.enums.SpaceTypeEnum;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.apache.shardingsphere.driver.jdbc.core.connection.ShardingSphereConnection;
import org.apache.shardingsphere.infra.metadata.database.rule.RuleMetaData;
import org.apache.shardingsphere.mode.manager.ContextManager;
import org.apache.shardingsphere.sharding.api.config.ShardingRuleConfiguration;
import org.apache.shardingsphere.sharding.api.config.rule.ShardingTableRuleConfiguration;
import org.apache.shardingsphere.sharding.rule.ShardingRule;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

@Slf4j
// @Component // 分库分表已停用：禁止启动时加载及刷新动态分表规则
public class DynamicShardingManager implements ApplicationRunner {

    @Resource
    private DataSource dataSource;

    private static final String LOGIC_TABLE_NAME = "picture";
    private static final String DATABASE_NAME = "logic_db"; // 配置文件中的数据库名称


    /**
     * 使用 Mapper，避免 DynamicShardingManager 和 SpaceService 循环依赖。
     */
    @Resource
    private SpaceMapper spaceMapper;

    /**
     * 等 Spring Boot 完全启动后再加载动态分片规则。
     */
    @Override
    public void run(ApplicationArguments args) {
        log.info("开始初始化动态分表配置");

        try {
            updateShardingTableNodes();
            log.info("动态分表配置初始化完成");
        } catch (Exception exception) {
            log.error("动态分表配置初始化失败", exception);
            throw exception;
        }
    }

    /**
     * 获取所有需要参与路由的图片表。
     */
    private Set<String> fetchAllPictureTableNames() {
        LambdaQueryWrapper<Space> queryWrapper =
                new LambdaQueryWrapper<>();

        queryWrapper
                .select(Space::getId)
                .eq(
                        Space::getSpaceType,
                        SpaceTypeEnum.TEAM.getValue()
                )
                .eq(
                        Space::getSpaceLevel,
                        SpaceLevelEnum.FLAGSHIP.getValue()
                );

        List<Space> spaceList = spaceMapper.selectList(queryWrapper);

        Set<String> tableNames = spaceList.stream()
                .map(Space::getId)
                .filter(Objects::nonNull)
                .map(this::getPhysicalTableName)
                .collect(Collectors.toCollection(LinkedHashSet::new));

        // 普通用户和普通空间使用主表
        tableNames.add(LOGIC_TABLE_NAME);

        return tableNames;
    }

    /**
     * 更新 actual-data-nodes。
     *
     * synchronized 防止两个空间同时创建时互相覆盖配置。
     */
    private synchronized void updateShardingTableNodes() {
        Set<String> tableNames = fetchAllPictureTableNames();

        ContextManager contextManager = getContextManager();

        if (!contextManager.getMetaDataContexts()
                .getMetaData()
                .containsDatabase(DATABASE_NAME)) {
            throw new IllegalStateException(
                    "未找到逻辑数据库 " + DATABASE_NAME
                            + "，请检查 sharding.yaml 中的 databaseName"
            );
        }

        RuleMetaData ruleMetaData =
                contextManager.getMetaDataContexts()
                        .getMetaData()
                        .getDatabase(DATABASE_NAME)
                        .getRuleMetaData();

        Optional<ShardingRule> optionalShardingRule =
                ruleMetaData.findSingleRule(ShardingRule.class);

        if (!optionalShardingRule.isPresent()) {
            throw new IllegalStateException(
                    "未找到 ShardingSphere 分片规则，请检查 sharding.yaml 中的 !SHARDING 规则"
            );
        }

        ShardingRuleConfiguration ruleConfiguration =
                (ShardingRuleConfiguration)
                        optionalShardingRule.get().getConfiguration();

        // 节点前缀必须是实际数据源名称，不能使用逻辑表名 picture。
        Set<String> dataSourceNames = optionalShardingRule.get()
                .getShardingTable(LOGIC_TABLE_NAME).getActualDataNodes().stream()
                .map(node -> node.getDataSourceName())
                .collect(Collectors.toSet());
        if (dataSourceNames.size() != 1) {
            throw new IllegalStateException("动态图片分表要求配置且仅配置一个数据源：" + dataSourceNames);
        }
        String dataSourceName = dataSourceNames.iterator().next();
        String newActualDataNodes = tableNames.stream()
                .map(tableName -> dataSourceName + "." + tableName)
                .collect(Collectors.joining(","));
        log.info("准备更新动态分表节点，actual-data-nodes = {}", newActualDataNodes);

        List<ShardingTableRuleConfiguration> updatedTableRules =
                ruleConfiguration.getTables()
                        .stream()
                        .map(oldTableRule -> {
                            if (!LOGIC_TABLE_NAME.equals(
                                    oldTableRule.getLogicTable())) {
                                return oldTableRule;
                            }

                            ShardingTableRuleConfiguration newTableRule =
                                    new ShardingTableRuleConfiguration(
                                            LOGIC_TABLE_NAME,
                                            newActualDataNodes
                                    );

                            newTableRule.setDatabaseShardingStrategy(
                                    oldTableRule.getDatabaseShardingStrategy()
                            );
                            newTableRule.setTableShardingStrategy(
                                    oldTableRule.getTableShardingStrategy()
                            );
                            newTableRule.setKeyGenerateStrategy(
                                    oldTableRule.getKeyGenerateStrategy()
                            );
                            newTableRule.setAuditStrategy(
                                    oldTableRule.getAuditStrategy()
                            );

                            return newTableRule;
                        })
                        .collect(Collectors.toList());

        ruleConfiguration.setTables(updatedTableRules);

        try {
            contextManager.getMetaDataContextManager()
                    .getDatabaseRuleConfigurationManager()
                    .refresh(DATABASE_NAME, ruleConfiguration, true);
            // refresh 已更新规则及表元数据；不要 reloadDatabase 重建并关闭底层连接池，
            // 否则外层 Hikari 复用的 ShardingSphereConnection 会引用已关闭的数据源。
        } catch (SQLException exception) {
            throw new IllegalStateException("刷新动态分表规则失败", exception);
        }

        log.info("动态分表规则更新成功");
    }

    /**
     * 创建旗舰版团队空间的图片表。
     */
    public void createSpacePictureTable(Space space) {
        if (!shouldCreateShardTable(space)) {
            return;
        }

        Long spaceId = space.getId();

        if (spaceId == null || spaceId <= 0) {
            throw new IllegalArgumentException(
                    "创建空间分表前必须先保存 Space 并生成 spaceId"
            );
        }

        String tableName = getPhysicalTableName(spaceId);

        String createTableSql = String.format(
                "CREATE TABLE IF NOT EXISTS `%s` LIKE `%s`",
                tableName,
                LOGIC_TABLE_NAME
        );

        try {
            log.info(
                    "开始创建图片分表，spaceId = {}，tableName = {}",
                    spaceId,
                    tableName
            );

            SqlRunner.db().update(createTableSql);

            updateShardingTableNodes();

            log.info(
                    "图片分表创建并加载成功，tableName = {}",
                    tableName
            );
        } catch (Exception exception) {
            log.error(
                    "创建图片分表失败，spaceId = {}，tableName = {}",
                    spaceId,
                    tableName,
                    exception
            );

            throw new IllegalStateException(
                    "创建图片分表失败：" + tableName,
                    exception
            );
        }
    }

    private boolean shouldCreateShardTable(Space space) {
        return space != null
                && Objects.equals(
                space.getSpaceType(),
                SpaceTypeEnum.TEAM.getValue()
        )
                && Objects.equals(
                space.getSpaceLevel(),
                SpaceLevelEnum.FLAGSHIP.getValue()
        );
    }

    private String getPhysicalTableName(Long spaceId) {
        return LOGIC_TABLE_NAME + "_" + spaceId;
    }

    /**
     * 获取 ShardingSphere ContextManager。
     */
    private ContextManager getContextManager() {
        try (Connection pooledConnection = dataSource.getConnection()) {
            ShardingSphereConnection connection =
                    pooledConnection.unwrap(ShardingSphereConnection.class);

            return connection.getContextManager();
        } catch (SQLException exception) {
            throw new IllegalStateException(
                    "当前 DataSource 不是 ShardingSphereDataSource，"
                            + "请检查是否同时配置了 spring.datasource",
                    exception
            );
        }
    }
}
