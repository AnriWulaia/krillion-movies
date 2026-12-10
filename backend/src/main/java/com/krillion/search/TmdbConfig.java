package com.krillion.search;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

import java.time.Clock;

@Configuration
@EnableConfigurationProperties(TmdbProperties.class)
public class TmdbConfig {

    @Bean
    TmdbClient tmdbClient(TmdbProperties props) {
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(props.connectTimeout());
        requestFactory.setReadTimeout(props.readTimeout());
        return new TmdbClient(props, RestClient.builder().requestFactory(requestFactory));
    }

    @Bean
    SearchCache searchCache(TmdbProperties props, Clock clock) {
        return new SearchCache(props.cacheTtl(), props.cacheMaxEntries(), clock);
    }
}
