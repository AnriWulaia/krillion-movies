# Running Krillion Movies with TMDB

## 1. Try TMDB locally first

1. Get a key at https://www.themoviedb.org/settings/api (the v3 key or the v4 read access token both work).
2. In `.env` at the project root:

   ```
   TMDB_API_KEY=...
   SEARCH_SOURCE=tmdb        # real search
   DEV_SEED=false            # stop the 7 hand-made prompts
   GENERATOR_ENABLED=true    # build each day from TMDB
   ```

3. Start Postgres and the backend:

   ```
   docker compose up -d --wait
   cd backend && ./mvnw spring-boot:run
   ```

   About 5 seconds after start-up the scheduler builds today and tomorrow (if they don't exist yet).
   The log lists each prompt and how many correct answers it has:

   ```
   Generated the daily set for 2026-12-13 in 41000 ms:
     Name a movie directed by Denis Villeneuve (12 answers)
     Name a horror movie from the 1980s (1874 answers)
     ...
   ```

   A day that already exists is left alone. To swap today's dev prompts for generated ones on a
   local database, delete today's set first (local data only):
   `DELETE FROM daily_set WHERE play_date >= CURRENT_DATE;` and restart the backend. Never on a
   live database: players would lose the day they are playing.

4. `cd frontend && npm run dev` and play at http://localhost:5173.

## 2. How the prompts are made

`backend/src/main/java/com/krillion/generation/`:

- `QuestionFactory` builds one prompt of a kind: a director's films, an actor's films or TV shows,
  the cast of a well-known movie, a genre in a decade, a studio, a TV network, a franchise, or a
  language and genre. Subjects come from TMDB's most-voted movies and shows and from the curated
  lists at the top of the file (studios, networks, franchises, genres, languages): edit those to
  change what gets asked.
- Every correct answer is stored with the prompt, so an obscure but right answer still scores.
  A prompt with more than `krillion.generator.max-answers` (3000) answers is skipped rather than
  stored in part, and one with fewer than `min-answers` (6) is too thin.
- The same person, movie, studio, network or franchise is not asked again within
  `avoid-repeat-days` (90).
- `TmdbQuestionGenerator` picks 7 kinds for the day, reads everything from TMDB first, then saves
  the day in one transaction. If TMDB is down it saves nothing and the scheduler tries again 5
  minutes later. Days are built one day ahead.

All settings: `GeneratorProperties` (`krillion.generator.*`).

## 3. Production

One server with Docker. `docker-compose.prod.yml` runs Postgres, the app (frontend and API in one
image, built from the `Dockerfile`) and Caddy, which gets and renews the HTTPS certificate.

1. Point the domain's DNS (an A record) at the server.
2. On the server, clone the repository and create `.env`:

   ```
   DB_USER=krillion
   DB_PASSWORD=<a long random password>
   TMDB_API_KEY=<your key>
   DOMAIN=<your domain>
   ```

3. Start it:

   ```
   docker compose -f docker-compose.prod.yml --env-file .env up -d --build
   ```

4. Update later with `git pull` and the same command.

The `prod` profile (`application-prod.yml`) switches the dev seed off, the generator and TMDB
search on, makes the session cookie HTTPS-only, and trusts the proxy's forwarded headers so the
rate limits see each player's own IP. Back up the `pgdata` volume (`pg_dump`) regularly: it holds
every account and score.

TMDB's terms ask for credit: the home screen and the FAQ carry it.
