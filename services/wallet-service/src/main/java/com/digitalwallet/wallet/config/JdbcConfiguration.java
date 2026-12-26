package com.digitalwallet.wallet.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.dao.CannotAcquireLockException;
import org.springframework.jdbc.support.SQLExceptionSubclassTranslator;
import org.springframework.jdbc.support.SQLExceptionTranslator;

@Configuration(proxyBeanMethods = false)
class JdbcConfiguration {

    private static final String LOCK_NOT_AVAILABLE = "55P03";

    /** Spring does not know PostgreSQL's lock timeout and would report it as an unknown error. */
    @Bean
    SQLExceptionTranslator sqlExceptionTranslator() {
        SQLExceptionSubclassTranslator translator = new SQLExceptionSubclassTranslator();
        translator.setCustomTranslator((task, sql, exception) ->
                LOCK_NOT_AVAILABLE.equals(exception.getSQLState())
                        ? new CannotAcquireLockException(task, exception)
                        : null);
        return translator;
    }
}
