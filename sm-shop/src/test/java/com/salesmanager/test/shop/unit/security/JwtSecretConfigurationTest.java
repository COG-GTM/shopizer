package com.salesmanager.test.shop.unit.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.security.SecureRandom;
import java.util.Base64;

import org.junit.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.core.env.StandardEnvironment;

import com.salesmanager.shop.store.security.JWTTokenUtil;

public class JwtSecretConfigurationTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withUserConfiguration(JWTTokenUtil.class)
            .withPropertyValues("jwt.expiration=3600");

    @Test
    public void startsWithMinimumLengthConfiguredKey() {
        byte[] key = new byte[64];
        new SecureRandom().nextBytes(key);
        contextRunner.withPropertyValues("jwt.secret=" + Base64.getEncoder().encodeToString(key))
                .run(context -> assertThat(context).hasSingleBean(JWTTokenUtil.class));
    }

    @Test
    public void failsToStartWithoutConfiguredKey() {
        contextRunner.withInitializer(context -> {
            context.getEnvironment().getPropertySources()
                    .remove(StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME);
            context.getEnvironment().getPropertySources()
                    .remove(StandardEnvironment.SYSTEM_PROPERTIES_PROPERTY_SOURCE_NAME);
            assertThat(context.getEnvironment().getProperty("jwt.secret")).isNull();
        }).run(context -> {
            assertThat(context.getStartupFailure())
                    .hasRootCauseInstanceOf(IllegalStateException.class)
                    .hasStackTraceContaining("JWT signing secret is not configured");
        });
    }

    @Test
    public void rejectsKeyOneByteBelowMinimumDuringBeanInitialization() {
        String key = Base64.getEncoder().encodeToString(new byte[63]);
        contextRunner.withPropertyValues("jwt.secret=" + key)
                .run(context -> assertThat(context.getStartupFailure())
                        .hasRootCauseInstanceOf(IllegalStateException.class)
                        .hasStackTraceContaining("JWT signing secret must decode to at least 64 bytes for HS512"));
    }
}
