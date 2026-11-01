package cz.tonda2.podtacky.features.recognition.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import cz.tonda2.podtacky.features.recognition.domain.ByteDescriptors
import cz.tonda2.podtacky.features.recognition.domain.FeatureMethod
import cz.tonda2.podtacky.features.recognition.domain.FloatDescriptors
import cz.tonda2.podtacky.features.recognition.domain.ImageFeatures
import kotlinx.coroutines.flow.Flow
import java.io.File
import java.nio.ByteBuffer

/**
 * Precomputed features of the collection photos.
 * Separate from the coaster database: features can always be computed again from the photos,
 * so they don't need migrations and are kept out of backups (noBackupFilesDir).
 */
@Database(version = 1, entities = [DbFeatures::class], exportSchema = false)
abstract class FeatureDatabase : RoomDatabase() {

    abstract fun featureDao(): FeatureDao

    companion object {
        fun newInstance(context: Context): FeatureDatabase {
            val file = File(context.noBackupFilesDir, "features.db")
            return Room.databaseBuilder(context, FeatureDatabase::class.java, file.path)
                .fallbackToDestructiveMigration()
                .build()
        }
    }
}

/**
 * Features of one photo found by one method. Photos are the key, not coasters:
 * editing a coaster creates a new coaster with the same photos, so their features stay valid.
 */
@Entity(tableName = "features", primaryKeys = ["photo", "method"])
class DbFeatures(
    val photo: String,
    val method: FeatureMethod,
    val descriptorSize: Int,
    val xs: ByteArray,
    val ys: ByteArray,
    val descriptors: ByteArray
)

data class MethodStats(
    val method: FeatureMethod,
    val photos: Int,
    val bytes: Long
)

@Dao
interface FeatureDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(features: DbFeatures)

    @Query("SELECT * FROM features WHERE photo = :photo AND method = :method")
    suspend fun get(photo: String, method: FeatureMethod): DbFeatures?

    @Query("SELECT DISTINCT photo FROM features")
    suspend fun getAllPhotos(): List<String>

    @Query("SELECT photo FROM features WHERE method = :method")
    suspend fun getPhotos(method: FeatureMethod): List<String>

    @Query("DELETE FROM features WHERE photo = :photo")
    suspend fun delete(photo: String)

    @Query("SELECT method, COUNT(*) AS photos, SUM(LENGTH(xs) + LENGTH(ys) + LENGTH(descriptors)) AS bytes FROM features GROUP BY method")
    fun getStats(): Flow<List<MethodStats>>
}

fun ImageFeatures.toDb(photo: String, method: FeatureMethod) = DbFeatures(
    photo = photo,
    method = method,
    descriptorSize = descriptors.size,
    xs = xs.toBytes(),
    ys = ys.toBytes(),
    descriptors = when (descriptors) {
        is ByteDescriptors -> descriptors.data
        is FloatDescriptors -> descriptors.data.toBytes()
    }
)

fun DbFeatures.toDomain() = ImageFeatures(
    xs = xs.toFloats(),
    ys = ys.toFloats(),
    descriptors = if (method == FeatureMethod.KAZE) {
        FloatDescriptors(descriptorSize, descriptors.toFloats())
    } else {
        ByteDescriptors(descriptorSize, descriptors)
    }
)

private fun FloatArray.toBytes(): ByteArray {
    val buffer = ByteBuffer.allocate(size * Float.SIZE_BYTES)
    buffer.asFloatBuffer().put(this)
    return buffer.array()
}

private fun ByteArray.toFloats(): FloatArray {
    val floats = FloatArray(size / Float.SIZE_BYTES)
    ByteBuffer.wrap(this).asFloatBuffer().get(floats)
    return floats
}
