package com.krillion.search;

import com.krillion.common.ServiceUnavailableException;
import com.krillion.question.TmdbType;
import com.krillion.search.dto.SearchResult;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.time.Duration;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.queryParam;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestToUriTemplate;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class TmdbClientTest {

    private static final String BASE = "https://tmdb.test/3";
    private static final String IMG = "https://img.test/w185";

    private static TmdbProperties props(String apiKey, int maxResults) {
        return new TmdbProperties(apiKey, BASE, IMG, "en-US",
                Duration.ofSeconds(1), Duration.ofSeconds(1), maxResults, Duration.ofMinutes(10), 100);
    }

    private MockRestServiceServer server;

    private TmdbClient client(TmdbProperties props) {
        RestClient.Builder builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        return new TmdbClient(props, builder);
    }

    @Test
    void mapsMovieResults() {
        TmdbClient client = client(props("v3key", 10));
        server.expect(requestToUriTemplate(BASE + "/search/movie?query={q}&include_adult=false&language=en-US&page=1&api_key=v3key", "inception"))
                .andRespond(withSuccess("""
                        {"page":1,"results":[
                          {"id":27205,"title":"Inception","release_date":"2010-07-15","poster_path":"/abc.jpg","popularity":80.1},
                          {"id":1,"title":"Inception: The Cobol Job","release_date":"","poster_path":null}
                        ]}""", MediaType.APPLICATION_JSON));

        List<SearchResult> results = client.search(TmdbType.MOVIE, "inception");

        assertThat(results).containsExactly(
                new SearchResult("movie", 27205, "Inception", 2010, IMG + "/abc.jpg", null),
                new SearchResult("movie", 1, "Inception: The Cobol Job", null, null, null));
        server.verify();
    }

    @Test
    void mapsTvAndPersonFields() {
        TmdbClient client = client(props("v3key", 10));
        server.expect(requestTo(org.hamcrest.Matchers.startsWith(BASE + "/search/tv")))
                .andRespond(withSuccess("""
                        {"results":[{"id":1396,"name":"Breaking Bad","first_air_date":"2008-01-20","poster_path":"/bb.jpg"}]}""",
                        MediaType.APPLICATION_JSON));
        assertThat(client.search(TmdbType.TV, "breaking"))
                .containsExactly(new SearchResult("tv", 1396, "Breaking Bad", 2008, IMG + "/bb.jpg", null));

        TmdbClient people = client(props("v3key", 10));
        server.expect(requestTo(org.hamcrest.Matchers.startsWith(BASE + "/search/person")))
                .andRespond(withSuccess("""
                        {"results":[{"id":6193,"name":"Leonardo DiCaprio","profile_path":"/leo.jpg","known_for_department":"Acting"}]}""",
                        MediaType.APPLICATION_JSON));
        assertThat(people.search(TmdbType.PERSON, "leo"))
                .containsExactly(new SearchResult("person", 6193, "Leonardo DiCaprio", null, IMG + "/leo.jpg", "Acting"));
    }

    @Test
    void multiSearchSkipsTypesWeCannotUse() {
        TmdbClient client = client(props("v3key", 10));
        server.expect(requestTo(org.hamcrest.Matchers.startsWith(BASE + "/search/multi")))
                .andRespond(withSuccess("""
                        {"results":[
                          {"id":10,"media_type":"collection","name":"Some Collection"},
                          {"id":27205,"media_type":"movie","title":"Inception","release_date":"2010-07-15"},
                          {"id":6193,"media_type":"person","name":"Leonardo DiCaprio","known_for_department":"Acting"}
                        ]}""", MediaType.APPLICATION_JSON));

        assertThat(client.search(null, "x")).extracting(SearchResult::mediaType)
                .containsExactly("movie", "person");
    }

    @Test
    void limitsTheNumberOfResults() {
        TmdbClient client = client(props("v3key", 2));
        server.expect(requestTo(org.hamcrest.Matchers.startsWith(BASE + "/search/movie")))
                .andRespond(withSuccess("""
                        {"results":[{"id":1,"title":"A"},{"id":2,"title":"B"},{"id":3,"title":"C"}]}""",
                        MediaType.APPLICATION_JSON));

        assertThat(client.search(TmdbType.MOVIE, "a")).hasSize(2);
    }

    @Test
    void encodesSpecialCharactersInTheQuery() {
        TmdbClient client = client(props("v3key", 10));
        server.expect(queryParam("query", "fast%20%26%20furious"))
                .andRespond(withSuccess("{\"results\":[]}", MediaType.APPLICATION_JSON));

        assertThat(client.search(TmdbType.MOVIE, "fast & furious")).isEmpty();
        server.verify();
    }

    @Test
    void sendsAV4TokenAsBearerHeaderNotInTheUrl() {
        String token = "eyJhbGciOiJIUzI1NiJ9.payload.sig";
        TmdbClient client = client(props(token, 10));
        server.expect(header("Authorization", "Bearer " + token))
                .andExpect(request -> assertThat(request.getURI().toString()).doesNotContain("api_key"))
                .andRespond(withSuccess("{\"results\":[]}", MediaType.APPLICATION_JSON));

        client.search(TmdbType.MOVIE, "x");
        server.verify();
    }

    @Test
    void tmdbErrorBecomesServiceUnavailable() {
        TmdbClient client = client(props("v3key", 10));
        server.expect(requestTo(org.hamcrest.Matchers.startsWith(BASE)))
                .andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS));

        assertThatThrownBy(() -> client.search(TmdbType.MOVIE, "x"))
                .isInstanceOf(ServiceUnavailableException.class);
    }

    @Test
    void missingApiKeyBecomesServiceUnavailableWithoutCallingTmdb() {
        TmdbClient client = client(props("", 10));

        assertThatThrownBy(() -> client.search(TmdbType.MOVIE, "x"))
                .isInstanceOf(ServiceUnavailableException.class)
                .hasMessageContaining("TMDB_API_KEY");
        server.verify();
    }

    @Test
    void parsesYears() {
        assertThat(TmdbClient.year("2010-07-15")).isEqualTo(2010);
        assertThat(TmdbClient.year("")).isNull();
        assertThat(TmdbClient.year(null)).isNull();
        assertThat(TmdbClient.year("abcd-01-01")).isNull();
    }
}
