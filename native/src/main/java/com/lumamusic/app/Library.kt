package com.lumamusic.app

import android.content.Context
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import androidx.room.*
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

// Persist only real songs and metadata returned by APIs or selected files.
@Entity(tableName = "tracks")
data class SavedTrack(
    @PrimaryKey val id: String,
    val title: String,
    val artist: String,
    val artwork: String = "",
    val audioUrl: String = "",
    val externalUrl: String = "",
    val source: String = "",
    val license: String = "",
    val genre: String = "",
    val addedAt: Long = System.currentTimeMillis(),
    val lastPlayed: Long = 0L,
    val plays: Int = 0,
    val skips: Int = 0,
    val album: String = "",
    val releaseDate: String = "",
    val favorite: Boolean = false
) {
    fun playable(): Boolean = audioUrl.startsWith("content://") ||
        ((source == "Internet Archive" || source == "Openverse") &&
            audioUrl.startsWith("https://") &&
            (license.startsWith("https://creativecommons.org/licenses/by/") ||
             license.startsWith("https://creativecommons.org/licenses/by-sa/") ||
             license.startsWith("https://creativecommons.org/publicdomain/zero/")))
}

@Entity(tableName = "playlists")
data class Playlist(
    @PrimaryKey val id: String,
    val name: String,
    val coverUri: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "playlist_entries", primaryKeys = ["playlistId", "trackId"])
data class PlaylistEntry(
    val playlistId: String,
    val trackId: String,
    val position: Int
)

@Dao interface LibraryDao {
    @Query("SELECT * FROM tracks ORDER BY addedAt DESC")
    fun allTracks(): Flow<List<SavedTrack>>

    @Query("SELECT * FROM tracks WHERE favorite = 1 ORDER BY addedAt DESC")
    fun favorites(): Flow<List<SavedTrack>>

    @Query("SELECT * FROM tracks WHERE plays > 0 ORDER BY lastPlayed DESC LIMIT 100")
    fun recent(): Flow<List<SavedTrack>>

    @Query("SELECT * FROM playlists ORDER BY createdAt DESC")
    fun playlists(): Flow<List<Playlist>>

    @Query("SELECT t.* FROM tracks t JOIN playlist_entries e ON e.trackId = t.id WHERE e.playlistId=:playlistId ORDER BY e.position")
    fun playlistTracks(playlistId: String): Flow<List<SavedTrack>>

    @Query("SELECT * FROM tracks WHERE id=:id LIMIT 1")
    suspend fun byId(id: String): SavedTrack?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putTrack(item: SavedTrack)

    @Query("UPDATE tracks SET favorite=:value WHERE id=:id")
    suspend fun setFavorite(id: String, value: Boolean)

    @Query("UPDATE tracks SET plays = plays + 1, lastPlayed=:at WHERE id=:id")
    suspend fun countPlay(id: String, at: Long)

    @Query("UPDATE tracks SET skips = skips + 1 WHERE id=:id")
    suspend fun countSkip(id: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putPlaylist(playlist: Playlist)

    @Query("UPDATE playlists SET coverUri=:uri WHERE id=:id")
    suspend fun setPlaylistCover(id:String,uri:String)

    @Query("DELETE FROM playlists WHERE id=:id")
    suspend fun deletePlaylist(id: String)

    @Query("DELETE FROM playlist_entries WHERE playlistId=:id")
    suspend fun clearPlaylist(id: String)

    @Query("SELECT * FROM playlist_entries WHERE playlistId=:id ORDER BY position")
    suspend fun orderedPlaylistEntries(id:String):List<PlaylistEntry>

    @Query("UPDATE playlist_entries SET position=:pos WHERE playlistId=:pid AND trackId=:tid")
    suspend fun setEntryPosition(pid:String,tid:String,pos:Int)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun addToPlaylist(item: PlaylistEntry)

    @Query("SELECT COALESCE(MAX(position), -1) + 1 FROM playlist_entries WHERE playlistId=:id")
    suspend fun nextPosition(id: String): Int

    @Query("DELETE FROM playlist_entries WHERE playlistId=:playlistId AND trackId=:trackId")
    suspend fun removeFromPlaylist(playlistId: String, trackId: String)

    @Query("SELECT t.* FROM tracks t WHERE t.audioUrl LIKE 'content://%' ORDER BY t.addedAt DESC")
    fun localTracks(): Flow<List<SavedTrack>>

    @Query("SELECT t.* FROM tracks t WHERE t.title LIKE '%' || :search || '%' OR t.artist LIKE '%' || :search || '%' ORDER BY lastPlayed DESC, addedAt DESC")
    fun findLocal(search: String): Flow<List<SavedTrack>>
}

@Database(entities=[SavedTrack::class,Playlist::class,PlaylistEntry::class], version=1, exportSchema=false)
abstract class LumaDatabase: RoomDatabase() {
    abstract fun library(): LibraryDao
    companion object {
        @Volatile private var instance: LumaDatabase?=null
        fun get(context:Context):LumaDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext, LumaDatabase::class.java, "luma-native.db"
                ).build().also { instance=it }
            }
    }
}

private val Context.preferenceStore by preferencesDataStore(name="luma_preferences")
data class LumaSettings(
    val language: String = "ru",
    val light: Boolean = false,
    val shuffle: Boolean = false,
    val repeat: String = "off",
    val cacheEnabled: Boolean = true
)
class SettingsStore(private val context:Context){
    private val language=stringPreferencesKey("language")
    private val light=booleanPreferencesKey("light")
    private val shuffle=booleanPreferencesKey("shuffle")
    private val repeat=stringPreferencesKey("repeat")
    val values:Flow<LumaSettings> = context.preferenceStore.data.map { p ->
        LumaSettings(p[language]?:"ru", p[light]?:false, p[shuffle]?:false, p[repeat]?:"off")
    }
    suspend fun language(value:String){context.preferenceStore.edit {it[language]=value}}
    suspend fun light(value:Boolean){context.preferenceStore.edit {it[light]=value}}
    suspend fun shuffle(value:Boolean){context.preferenceStore.edit {it[shuffle]=value}}
    suspend fun repeat(value:String){context.preferenceStore.edit {it[repeat]=value}}
}
