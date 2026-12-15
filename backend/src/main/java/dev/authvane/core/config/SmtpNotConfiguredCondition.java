package dev.authvane.core.config;

import org.springframework.context.annotation.Condition;
import org.springframework.context.annotation.ConditionContext;
import org.springframework.core.type.AnnotatedTypeMetadata;
import org.springframework.util.StringUtils;

public class SmtpNotConfiguredCondition implements Condition {

    @Override
    public boolean matches(ConditionContext context, AnnotatedTypeMetadata metadata) {
        // @ConditionalOnProperty treats an empty value as set, so check for text explicitly
        return !StringUtils.hasText(context.getEnvironment().getProperty("spring.mail.host"));
    }
}
