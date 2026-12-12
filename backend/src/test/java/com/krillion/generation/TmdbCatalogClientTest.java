package com.krillion.generation;

import com.krillion.search.TmdbProperties;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.ExpectedCount;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.time.Duration;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.queryParam;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;
import static org.hamcrest.Matchers.startsWith;

class TmdbCatalogClientTest {

    private static final String BASE = "https://tmdb.test/3";

    private MockRestServiceServer server;

    private TmdbCatalogClient client() {
        TmdbProperties props = new TmdbProperties("v3key", BASE, "https://img.test", "en-US",
                Duration.ofSeconds(1), Duration.ofSeconds(1), 10, Duration.ofMinutes(10), 100);
        RestClient.Builder builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        return new TmdbCatalogClient(props, builder, Duration.ZERO);
    }

    @Test
    void readsADiscoverPageAndLeavesOutAdultTitles() {
        TmdbCatalogClient client = client();
        server.expect(requestTo(startsWith(BASE + "/discover/movie")))
                .andExpect(queryParam("with_genres", "27"))
                .andExpect(queryParam("include_adult", "false"))
                .andExpect(queryParam("page", "2"))
                .andExpect(queryParam("api_key", "v3key"))
                .andRespond(withSuccess("""
                        {"page":2,"total_pages":3,"total_results":45,"results":[
                          {"id":694,"title":"The Shining","release_date":"1980-05-23","popularity":40.5},
                          {"id":9,"title":"Not for here","adult":true,"release_date":"1985-01-01"},
                          {"id":10,"title":"No date","release_date":""}
                        ]}""", MediaType.APPLICATION_JSON));

        TmdbCatalog.Page page = client.discoverMovies(Map.of("with_genres", "27"), 2);

        assertThat(page.totalPages()).isEqualTo(3);
        assertThat(page.totalResults()).isEqualTo(45);
        assertThat(page.results()).containsExactly(
                new TmdbCatalog.Title(694, "The Shining", 1980, 40.5),
                new TmdbCatalog.Title(10, "No date", null, 0));
        server.verify();
    }

    @Test
    void waitsAndRetriesWhenTmdbSaysSlowDown() {
        TmdbCatalogClient client = client();
        HttpHeaders retry = new HttpHeaders();
        retry.add("Retry-After", "1");
        server.expect(ExpectedCount.once(), requestTo(startsWith(BASE + "/movie/27205/credits")))
                .andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS).headers(retry));
        server.expect(ExpectedCount.once(), requestTo(startsWith(BASE + "/movie/27205/credits")))
                .andRespond(withSuccess("""
                        {"cast":[{"id":2,"name":"Second","order":1},{"id":1,"name":"First","order":0,"popularity":9}],
                         "crew":[{"id":525,"name":"Christopher Nolan","job":"Director"}]}""", MediaType.APPLICATION_JSON));

        assertThat(client.movieCast(27205)).extracting(TmdbCatalog.CastMember::name).containsExactly("First", "Second");
        server.verify();
    }

    @Test
    void personCreditsKeepOneEntryPerTitle() {
        TmdbCatalogClient client = client();
        server.expect(requestTo(startsWith(BASE + "/person/31/movie_credits")))
                .andRespond(withSuccess("""
                        {"cast":[
                          {"id":13,"title":"Forrest Gump","release_date":"1994-06-23","popularity":50},
                          {"id":13,"title":"Forrest Gump","release_date":"1994-06-23","popularity":50},
                          {"id":862,"title":"Toy Story","release_date":"1995-10-30","popularity":80}
                        ]}""", MediaType.APPLICATION_JSON));

        assertThat(client.personMovieCast(31)).extracting(TmdbCatalog.Title::id).containsExactly(13L, 862L);
    }
}
