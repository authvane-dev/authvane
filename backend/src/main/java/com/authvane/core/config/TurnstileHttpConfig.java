package com.authvane.core.config;

import java.net.http.HttpClient;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

@Configuration
public class TurnstileHttpConfig {

    @Bean(name = "turnstileRestClient")
    public RestClient turnstileRestClient(AuthvaneProperties authvaneProperties) {
        AuthvaneProperties.Turnstile settings = authvaneProperties.getTurnstile();
        HttpClient httpClient =
                HttpClient.newBuilder()
                        .connectTimeout(settings.getConnectTimeout())
                        .followRedirects(HttpClient.Redirect.NEVER)
                        .build();
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(settings.getReadTimeout());
        return RestClient.builder()
                .baseUrl(settings.getSiteverifyUrl())
                .requestFactory(requestFactory)
                .build();
    }
}
