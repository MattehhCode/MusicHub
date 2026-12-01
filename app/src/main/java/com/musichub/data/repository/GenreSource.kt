package com.musichub.data.repository

/** Sorgente dei generi musicali di un artista. */
interface GenreSource {
    /**
     * @return la lista dei generi (vuota se l'artista non è stato trovato o non ha generi),
     * oppure null in caso di errore temporaneo (rete, limite di richieste): in quel caso non si memorizza nulla.
     */
    suspend fun fetchGenres(artist: String): List<String>?
}
