package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface InstanceDao {
    @Query("SELECT * FROM instances ORDER BY createdAt ASC")
    fun observeAll(): Flow<List<InstanceEntity>>

    @Query("SELECT * FROM instances WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): InstanceEntity?

    @Query("SELECT COUNT(*) FROM instances")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(instance: InstanceEntity)

    @Update
    suspend fun update(instance: InstanceEntity)

    @Query("DELETE FROM instances WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Dao
interface InstalledModDao {
    @Query("SELECT * FROM installed_mods ORDER BY installedAt DESC")
    fun observeAll(): Flow<List<InstalledModEntity>>

    @Query("SELECT * FROM installed_mods WHERE instanceId = :instanceId")
    suspend fun getByInstance(instanceId: String): List<InstalledModEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(mod: InstalledModEntity)

    @Query("UPDATE installed_mods SET isEnabled = :enabled, fileName = :newFileName WHERE id = :id")
    suspend fun updateEnabledState(id: String, enabled: Boolean, newFileName: String)

    @Query("DELETE FROM installed_mods WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM installed_mods WHERE instanceId = :instanceId")
    suspend fun deleteByInstance(instanceId: String)
}

@Dao
interface PlayerSkinDao {
    @Query("SELECT * FROM player_skins ORDER BY isActive DESC, createdAt DESC")
    fun observeAll(): Flow<List<PlayerSkinEntity>>

    @Query("SELECT COUNT(*) FROM player_skins")
    suspend fun count(): Int

    @Query("SELECT * FROM player_skins WHERE isActive = 1 LIMIT 1")
    suspend fun getActive(): PlayerSkinEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(skin: PlayerSkinEntity)

    @Query("UPDATE player_skins SET isActive = CASE WHEN id = :id THEN 1 ELSE 0 END")
    suspend fun setActive(id: String)

    @Query("UPDATE player_skins SET modelType = :modelType WHERE id = :id")
    suspend fun updateModelType(id: String, modelType: String)

    @Query("DELETE FROM player_skins WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Dao
interface AccountDao {
    @Query("SELECT * FROM accounts ORDER BY isActive DESC, createdAt ASC")
    fun observeAll(): Flow<List<AccountEntity>>

    @Query("SELECT COUNT(*) FROM accounts")
    suspend fun count(): Int

    @Query("SELECT * FROM accounts WHERE isActive = 1 LIMIT 1")
    suspend fun getActive(): AccountEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(account: AccountEntity)

    @Query("UPDATE accounts SET isActive = CASE WHEN id = :id THEN 1 ELSE 0 END")
    suspend fun setActive(id: String)

    @Query("DELETE FROM accounts WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM accounts WHERE accountType = :accountType")
    suspend fun deleteByType(accountType: String)
}

@Dao
interface ControlLayoutDao {
    @Query("SELECT * FROM control_layouts ORDER BY isActive DESC, createdAt ASC")
    fun observeAll(): Flow<List<ControlLayoutEntity>>

    @Query("SELECT COUNT(*) FROM control_layouts")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(layout: ControlLayoutEntity)

    @Query("UPDATE control_layouts SET isActive = CASE WHEN id = :id THEN 1 ELSE 0 END")
    suspend fun setActive(id: String)

    @Query("DELETE FROM control_layouts WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Dao
interface ServerDao {
    @Query("SELECT * FROM servers ORDER BY createdAt ASC")
    fun observeAll(): Flow<List<ServerEntryEntity>>

    @Query("SELECT COUNT(*) FROM servers")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(server: ServerEntryEntity)

    @Query("DELETE FROM servers WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Dao
interface ConsoleLogDao {
    @Query("SELECT * FROM console_logs ORDER BY id ASC")
    fun observeAll(): Flow<List<ConsoleLogEntity>>

    @Insert
    suspend fun insert(entry: ConsoleLogEntity)

    @Query("DELETE FROM console_logs")
    suspend fun clearAll()

    @Query("DELETE FROM console_logs WHERE id NOT IN (SELECT id FROM console_logs ORDER BY id DESC LIMIT 400)")
    suspend fun trimOld()
}
