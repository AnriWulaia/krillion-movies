package com.krillion.generation;

import com.krillion.daily.DailySetQuestionRepository;
import com.krillion.daily.DailySetRepository;
import com.krillion.question.QuestionRepository;
import com.krillion.search.TmdbProperties;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.client.RestClient;

/** Turns on the TMDB question generator with krillion.generator.enabled=true. */
@Configuration
@EnableConfigurationProperties(GeneratorProperties.class)
@ConditionalOnProperty(name = "krillion.generator.enabled", havingValue = "true")
public class GenerationConfig {

    @Bean
    TmdbCatalog tmdbCatalog(TmdbProperties tmdb, GeneratorProperties props) {
        if (!tmdb.hasApiKey()) {
            throw new IllegalStateException("krillion.generator.enabled needs TMDB_API_KEY");
        }
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(tmdb.connectTimeout());
        requestFactory.setReadTimeout(props.readTimeout());
        return new TmdbCatalogClient(tmdb, RestClient.builder().requestFactory(requestFactory), props.callSpacing());
    }

    @Bean
    TmdbQuestionGenerator tmdbQuestionGenerator(TmdbCatalog catalog, GeneratorProperties props,
                                                DailySetRepository dailySets,
                                                DailySetQuestionRepository dailySetQuestions,
                                                QuestionRepository questions, JdbcTemplate jdbc,
                                                TransactionTemplate tx,
                                                @Value("${krillion.dev-seed:false}") boolean devSeed) {
        if (devSeed) {
            throw new IllegalStateException(
                    "krillion.generator.enabled and krillion.dev-seed are both on: turn the dev seed off (DEV_SEED=false)");
        }
        return new TmdbQuestionGenerator(new QuestionFactory(catalog, props), props, dailySets,
                dailySetQuestions, questions, jdbc, tx);
    }
}
