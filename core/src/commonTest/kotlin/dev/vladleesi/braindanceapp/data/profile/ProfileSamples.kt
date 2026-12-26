// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.profile

/**
 * Real answers of the backend's profile routes (contract 1.4.0), recorded by the backend's own server code from
 * synthetic data, with the request ID replaced. The tests decode them, so a change in what the backend sends shows
 * here.
 */
internal object ProfileSamples {
    const val OVERVIEW =
        "{\"handle\":\"Ann_Plays\",\"display_name\":\"Ann\",\"bio\":\"RPGs mostly.\\nSlow games too.\"," +
            "\"joined\":\"2026-12\",\"games\":{\"counts\":{\"total\":6,\"backlog\":1,\"playing\":2,\"paused\":1," +
            "\"completed\":1,\"dropped\":1},\"playing\":[{\"igdb_game_id\":2,\"name\":\"Game 2\"," +
            "\"cover\":{\"url\":\"//images.igdb.com/igdb/image/upload/t_thumb/co2.jpg\"}," +
            "\"release\":{\"date\":\"2023-11-14\",\"precision\":\"day\"}},{\"igdb_game_id\":1," +
            "\"name\":\"Game 1\",\"cover\":{\"url\":\"//images.igdb.com/igdb/image/upload/t_thumb/co1.jpg\"}," +
            "\"release\":{\"date\":\"2023-11-14\",\"precision\":\"day\"}}],\"completed\":[{\"igdb_game_id\":3," +
            "\"name\":\"Game 3\",\"cover\":{\"url\":\"//images.igdb.com/igdb/image/upload/t_thumb/co3.jpg\"}," +
            "\"release\":{\"date\":\"2023-11-14\",\"precision\":\"day\"}}]},\"wishlist\":{\"count\":2," +
            "\"items\":[{\"igdb_game_id\":8,\"name\":\"Game 8\"," +
            "\"cover\":{\"url\":\"//images.igdb.com/igdb/image/upload/t_thumb/co8.jpg\"}," +
            "\"release\":{\"date\":\"2023-11-14\",\"precision\":\"day\"}},{\"igdb_game_id\":7," +
            "\"name\":\"Game 7\",\"cover\":{\"url\":\"//images.igdb.com/igdb/image/upload/t_thumb/co7.jpg\"}," +
            "\"release\":{\"date\":\"2023-11-14\",\"precision\":\"day\"}}]},\"lists\":{\"count\":1," +
            "\"items\":[{\"id\":\"023d5693-5992-432a-9e19-5ad39c7a76fc\",\"name\":\"Cozy games\"," +
            "\"description\":\"For rainy days\",\"game_count\":2,\"updated_on\":\"2026-12-02\"," +
            "\"covers\":[{\"url\":\"//images.igdb.com/igdb/image/upload/t_thumb/co1.jpg\"}," +
            "{\"url\":\"//images.igdb.com/igdb/image/upload/t_thumb/co3.jpg\"}]}]}}"

    const val GAMES_PAGE_ONE =
        "{\"items\":[{\"igdb_game_id\":6,\"status\":\"dropped\",\"name\":\"Game 6\"," +
            "\"cover\":{\"url\":\"//images.igdb.com/igdb/image/upload/t_thumb/co6.jpg\"}," +
            "\"release\":{\"date\":\"2023-11-14\",\"precision\":\"day\"}},{\"igdb_game_id\":5," +
            "\"status\":\"paused\",\"name\":\"Game 5\"," +
            "\"cover\":{\"url\":\"//images.igdb.com/igdb/image/upload/t_thumb/co5.jpg\"}," +
            "\"release\":{\"date\":\"2023-11-14\",\"precision\":\"day\"}}],\"total\":6," +
            "\"next_cursor\":\"Z1neBdpgVI5GLOMN7jAx1nqVb9lf8HnFly_JOS0bMJdJI6tC85xnKq5GVNM\"}"

    const val GAMES_PAGE_TWO =
        "{\"items\":[{\"igdb_game_id\":4,\"status\":\"backlog\",\"name\":\"Game 4\"," +
            "\"cover\":{\"url\":\"//images.igdb.com/igdb/image/upload/t_thumb/co4.jpg\"}," +
            "\"release\":{\"date\":\"2023-11-14\",\"precision\":\"day\"}},{\"igdb_game_id\":3," +
            "\"status\":\"completed\",\"name\":\"Game 3\"," +
            "\"cover\":{\"url\":\"//images.igdb.com/igdb/image/upload/t_thumb/co3.jpg\"}," +
            "\"release\":{\"date\":\"2023-11-14\",\"precision\":\"day\"}}],\"total\":6," +
            "\"next_cursor\":\"AUD6mURmu41DeWutn9YwJaQppqbsOEjzKWW6L341eyiGCyIun4fcrhqvA5w\"}"

    const val GAMES_PLAYING_BY_NAME =
        "{\"items\":[{\"igdb_game_id\":1,\"status\":\"playing\",\"name\":\"Game 1\"," +
            "\"cover\":{\"url\":\"//images.igdb.com/igdb/image/upload/t_thumb/co1.jpg\"}," +
            "\"release\":{\"date\":\"2023-11-14\",\"precision\":\"day\"}},{\"igdb_game_id\":2," +
            "\"status\":\"playing\",\"name\":\"Game 2\"," +
            "\"cover\":{\"url\":\"//images.igdb.com/igdb/image/upload/t_thumb/co2.jpg\"}," +
            "\"release\":{\"date\":\"2023-11-14\",\"precision\":\"day\"}}],\"total\":2,\"next_cursor\":null}"

    const val WISHLIST =
        "{\"items\":[{\"igdb_game_id\":7,\"name\":\"Game 7\"," +
            "\"cover\":{\"url\":\"//images.igdb.com/igdb/image/upload/t_thumb/co7.jpg\"}," +
            "\"release\":{\"date\":\"2023-11-14\",\"precision\":\"day\"}},{\"igdb_game_id\":8," +
            "\"name\":\"Game 8\",\"cover\":{\"url\":\"//images.igdb.com/igdb/image/upload/t_thumb/co8.jpg\"}," +
            "\"release\":{\"date\":\"2023-11-14\",\"precision\":\"day\"}}],\"total\":2,\"next_cursor\":null}"

    const val LISTS =
        "{\"items\":[{\"id\":\"023d5693-5992-432a-9e19-5ad39c7a76fc\",\"name\":\"Cozy games\"," +
            "\"description\":\"For rainy days\",\"game_count\":2,\"updated_on\":\"2026-12-02\"," +
            "\"covers\":[{\"url\":\"//images.igdb.com/igdb/image/upload/t_thumb/co1.jpg\"}," +
            "{\"url\":\"//images.igdb.com/igdb/image/upload/t_thumb/co3.jpg\"}]}],\"total\":1," +
            "\"next_cursor\":null}"

    const val LIST =
        "{\"list\":{\"id\":\"023d5693-5992-432a-9e19-5ad39c7a76fc\",\"name\":\"Cozy games\"," +
            "\"description\":\"For rainy days\",\"game_count\":2,\"updated_on\":\"2026-12-02\"}," +
            "\"items\":[{\"igdb_game_id\":1,\"name\":\"Game 1\"," +
            "\"cover\":{\"url\":\"//images.igdb.com/igdb/image/upload/t_thumb/co1.jpg\"}," +
            "\"release\":{\"date\":\"2023-11-14\",\"precision\":\"day\"}},{\"igdb_game_id\":3," +
            "\"name\":\"Game 3\",\"cover\":{\"url\":\"//images.igdb.com/igdb/image/upload/t_thumb/co3.jpg\"}," +
            "\"release\":{\"date\":\"2023-11-14\",\"precision\":\"day\"}}],\"total\":2,\"next_cursor\":null}"

    const val NOT_AVAILABLE =
        "{\"error\":{\"code\":\"not_found\",\"message\":\"Not found\",\"request_id\":\"r\"}}"

    const val BAD_STATUS =
        "{\"error\":{\"code\":\"invalid_status\",\"message\":\"Invalid request\",\"request_id\":\"r\"}}"

    const val OWN =
        "{\"handle\":\"Ann_Plays\",\"display_name\":\"Ann\",\"bio\":\"RPGs mostly.\\nSlow games too.\"," +
            "\"public_profile\":true,\"show_games\":true,\"show_wishlist\":true,\"hidden\":false}"

    const val OWN_EMPTY =
        "{\"handle\":null,\"display_name\":null,\"bio\":null,\"public_profile\":false,\"show_games\":false," +
            "\"show_wishlist\":false,\"hidden\":false}"

    const val HANDLE_REQUIRED =
        "{\"error\":{\"code\":\"handle_required\",\"message\":\"Choose a handle\",\"request_id\":\"r\"}}"

    const val HANDLE_TAKEN =
        "{\"error\":{\"code\":\"handle_taken\",\"message\":\"That handle is taken\",\"request_id\":\"r\"}}"

    const val INVALID_BIO =
        "{\"error\":{\"code\":\"invalid_bio\",\"message\":\"Invalid profile\",\"request_id\":\"r\"}}"
}
