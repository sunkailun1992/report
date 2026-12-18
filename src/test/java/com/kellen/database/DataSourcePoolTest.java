package com.kellen.database;

import com.alibaba.druid.pool.DruidDataSource;
import com.alibaba.druid.spring.boot4.autoconfigure.DruidDataSourceAutoConfigure;
import com.baomidou.dynamic.datasource.DynamicRoutingDataSource;
import com.baomidou.dynamic.datasource.ds.ItemDataSource;
import com.baomidou.dynamic.datasource.spring.boot.autoconfigure.DynamicDataSourceAutoConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.core.env.PropertySource;
import org.springframework.core.io.ClassPathResource;

import javax.sql.DataSource;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 本服务 {@code application.yml} 的数据源块经真实的 dynamic-datasource 与 Druid 自动配置建出 master、gray 两个池，
 * 两个池借连接都最多等 1 秒：比 Dubbo 调用方的超时（Triple 缺省 3 秒）短，提供方先放弃，调用方拿到的是明确的失败而不是超时。
 * 键名写错时 Druid 会退回不限时等待，所以从真实的池上读，不读 YAML 文本。
 *
 * <p>地址与账号在 Nacos，这里换成不可达的合成地址；池按需初始化、不连库；Seata 代理关掉（代理一建就要连库读元数据），
 * 其余取 {@code application.yml} 原样。</p>
 */
class DataSourcePoolTest {

    /** 不可达的合成地址；不带 connectTimeout、socketTimeout，Druid 才不会拿 URL 里的秒数覆盖毫秒设置。 */
    private static final String UNREACHABLE = "jdbc:postgresql://127.0.0.1:1/fleet_pg_test_none";

    @Test
    void bothPoolsWaitAtMostOneSecondForAConnection() {
        new ApplicationContextRunner()
                .withInitializer(context -> context.getEnvironment().getPropertySources().addLast(applicationYml()))
                .withConfiguration(AutoConfigurations.of(DynamicDataSourceAutoConfiguration.class, DruidDataSourceAutoConfigure.class))
                .withPropertyValues(nacosKeys("master"))
                .withPropertyValues(nacosKeys("gray"))
                .withPropertyValues("spring.datasource.dynamic.lazy=true", "spring.datasource.dynamic.seata=false")
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    Map<String, Long> maxWaitMillis = new TreeMap<>();
                    context.getBean(DynamicRoutingDataSource.class).getDataSources()
                            .forEach((name, pool) -> maxWaitMillis.put(name, druid(pool).getMaxWait()));
                    assertThat(maxWaitMillis).as("各池借连接最多等的毫秒数")
                            .containsExactlyInAnyOrderEntriesOf(Map.of("master", 1000L, "gray", 1000L));
                });
    }

    /** 主代码资源里的 {@code application.yml}，只有一段。 */
    private static PropertySource<?> applicationYml() {
        try {
            List<PropertySource<?>> documents = new YamlPropertySourceLoader()
                    .load("application.yml", new ClassPathResource("application.yml"));
            assertThat(documents).hasSize(1);
            return documents.getFirst();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Nacos {@code report-spring.yaml} 里一个池的地址与账号，换成合成值。 */
    private static String[] nacosKeys(String pool) {
        String prefix = "spring.datasource.dynamic.datasource." + pool + ".";
        return new String[]{prefix + "url=" + UNREACHABLE, prefix + "username=fixture", prefix + "password=synthetic-fixture",
                prefix + "driver-class-name=org.postgresql.Driver"};
    }

    private static DruidDataSource druid(DataSource pool) {
        assertThat(pool).isInstanceOf(ItemDataSource.class);
        DataSource real = ((ItemDataSource) pool).getRealDataSource();
        assertThat(real).isInstanceOf(DruidDataSource.class);
        return (DruidDataSource) real;
    }
}
