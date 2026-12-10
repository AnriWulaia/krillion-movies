package com.krillion.search;

import com.krillion.search.dto.SearchResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** Autocomplete for the guess box: GET /api/search?q=incep&type=movie */
@RestController
@RequestMapping("/api/search")
public class SearchController {

    private final SearchService searchService;

    public SearchController(SearchService searchService) {
        this.searchService = searchService;
    }

    // q is checked in SearchService, so a missing q gives the same JSON error as an empty one
    @GetMapping
    public List<SearchResult> search(@RequestParam(required = false) String q,
                                     @RequestParam(required = false) String type) {
        return searchService.search(q, type);
    }
}
