package com.authvane.core.config;

import java.net.http.HttpClient;
import java.time.Duration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

@Configuration
public class IdentityProviderHttpConfig {

    private static final Duration TIMEOUT = Duration.ofSeconds(5);

    @Bean(name = "identityProviderRestClient")
    public RestClient identityProviderRestClient() {
        HttpClient httpClient =
                HttpClient.newBuilder()
                        .connectTimeout(TIMEOUT)
                        .followRedirects(HttpClient.Redirect.NEVER)
                        .build();
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(TIMEOUT);
        return RestClient.builder().requestFactory(requestFactory).build();
    }
}
