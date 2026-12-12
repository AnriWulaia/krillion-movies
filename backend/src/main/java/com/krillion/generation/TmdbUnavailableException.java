package com.krillion.generation;

/** TMDB could not be reached or would not answer; the generator tries again on the next run. */
public class TmdbUnavailableException extends RuntimeException {

    public TmdbUnavailableException(String message, Throwable cause) {
        super(message, cause);
    }
}
