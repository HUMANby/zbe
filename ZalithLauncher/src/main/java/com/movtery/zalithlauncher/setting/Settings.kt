package com.movtery.zalithlauncher.setting

import androidx.annotation.CheckResult
import com.google.gson.Gson
import com.google.gson.GsonBuilder
import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.google.gson.JsonPrimitive
import com.movtery.zalithlauncher.event.single.SettingsChangeEvent
import com.movtery.zalithlauncher.feature.log.Logging
import com.movtery.zalithlauncher.setting.unit.AbstractSettingUnit
import com.movtery.zalithlauncher.utils.path.PathManager
import net.kdt.pojavlaunch.Tools
import org.apache.commons.io.FileUtils
import org.greenrobot.eventbus.EventBus
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.concurrent.ConcurrentHashMap

class Settings {
    companion object {
        private val GSON: Gson = GsonBuilder().disableHtmlEscaping().create()

        private val settingsLock = Any()
        private var settingsMap = ConcurrentHashMap<String, SettingAttribute>()

        /**
         * Parses settings JSON. Two shapes are accepted so hand-written files work too:
         *  - the launcher's own list format: [{"key":"renderer","value":"opengles2"}, ...]
         *  - a plain object:                 {"renderer":"opengles2","resolutionRatio":80}
         * Entries that cannot be understood are skipped instead of discarding the whole file.
         */
        @Suppress("DEPRECATION")
        private fun parseJsonText(text: String): JsonElement = JsonParser().parse(text)

        private fun parseSettings(jsonString: String): Map<String, SettingAttribute> {
            val text = jsonString.trim().removePrefix("\uFEFF").trim()
            if (text.isEmpty()) return emptyMap()

            val result = LinkedHashMap<String, SettingAttribute>()
            when (val root: JsonElement = parseJsonText(text)) {
                is JsonArray -> root.forEach { element ->
                    val obj = element as? JsonObject ?: return@forEach
                    val key = obj.get("key")?.takeIf { it.isJsonPrimitive }?.asString
                    if (key.isNullOrBlank()) return@forEach
                    val value = obj.get("value")?.takeIf { it.isJsonPrimitive }?.asString
                    result[key] = SettingAttribute(key, value)
                }
                is JsonObject -> root.entrySet().forEach { (key, element) ->
                    if (key.isBlank() || !element.isJsonPrimitive) return@forEach
                    result[key] = SettingAttribute(key, element.asString)
                }
                else -> throw IllegalArgumentException("Settings JSON must be an array or an object")
            }
            return result
        }

        private fun refreshSettingsMap(): Map<String, SettingAttribute> {
            return PathManager.FILE_SETTINGS.takeIf { it.exists() }?.let { file ->
                try {
                    parseSettings(Tools.read(file))
                } catch (e: Exception) {
                    Logging.e("Settings", "Failed to refresh settings: ${Tools.printToString(e)}")
                    backupBrokenFile(file)
                    emptyMap()
                }
            } ?: emptyMap()
        }

        /** Keeps a copy of an unreadable settings file, so the next save does not silently destroy it. */
        private fun backupBrokenFile(file: File) {
            runCatching {
                val backup = File(file.parentFile, file.name + ".broken")
                if (!backup.exists()) file.copyTo(backup)
            }
        }

        /** Writes through a temp file, so a crash mid-write can never leave a half-written settings file. */
        private fun writeAtomically(target: File, content: String) {
            val tmp = File(target.parentFile, target.name + ".tmp")
            FileUtils.write(tmp, content, Charsets.UTF_8)
            try {
                Files.move(tmp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
            } catch (_: Exception) {
                Files.move(tmp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
            }
        }

        /**
         * Exports every stored setting as a readable JSON object, e.g. {"renderer":"opengles2","resolutionRatio":80}.
         */
        @JvmStatic
        fun exportToJson(): String {
            val obj = JsonObject()
            settingsMap.values.sortedBy { it.key }.forEach { attr ->
                val v = attr.value ?: return@forEach
                when {
                    v == "true" || v == "false" -> obj.add(attr.key, JsonPrimitive(v.toBoolean()))
                    v.toLongOrNull() != null -> obj.add(attr.key, JsonPrimitive(v.toLong()))
                    else -> obj.add(attr.key, JsonPrimitive(v))
                }
            }
            return GSON.newBuilder().setPrettyPrinting().create().toJson(obj)
        }

        /**
         * Imports settings from JSON text (either supported shape). Existing settings that are not
         * present in the JSON are kept.
         * @return how many settings were imported
         * @throws IllegalArgumentException if the text is not valid settings JSON
         */
        @JvmStatic
        fun importFromJson(json: String): Int {
            val parsed = try {
                parseSettings(json)
            } catch (e: Exception) {
                throw IllegalArgumentException("Invalid settings JSON", e)
            }
            if (parsed.isEmpty()) return 0
            val builder = Manager.SettingBuilder()
            parsed.values.forEach { attr -> attr.value?.let { builder.put(attr.key, it) } }
            builder.save()
            return parsed.size
        }

        /**
         * 刷新启动器的所有设置项
         */
        @Synchronized
        fun refreshSettings() {
            settingsMap = ConcurrentHashMap(refreshSettingsMap())
        }
    }

    class Manager private constructor() {
        companion object {
            /**
             * 在启动器设置中获取键对应的值
             */
            fun <T> getValue(key: String, defaultValue: T, parser: (String) -> T?): T {
                return settingsMap[key]?.value?.let { parser(it) } ?: defaultValue
            }

            /**
             * 检查启动器设置中，是否存在某个键
             */
            @JvmStatic
            fun contains(key: String): Boolean {
                return settingsMap.containsKey(key)
            }

            /**
             * 在启动器设置中存入键值
             */
            @JvmStatic
            @CheckResult
            fun put(key: String, value: Any) = SettingBuilder().put(key, value)
        }

        class SettingBuilder {
            private val valueMap = ConcurrentHashMap<String, Any>()

            /**
             * 在启动器设置中存入键值
             */
            @CheckResult
            fun put(key: String, value: Any): SettingBuilder {
                valueMap[key] = value
                return this
            }

            /**
             * 在启动器设置中存入键值
             * @param unit 设置单元
             */
            @CheckResult
            fun put(unit: AbstractSettingUnit<*>, value: Any): SettingBuilder {
                return put(unit.key, value)
            }

            fun save() {
                val settingsFile = PathManager.FILE_SETTINGS
                val newSettings = ConcurrentHashMap(settingsMap)

                valueMap.forEach { (key, value) ->
                    newSettings[key] = SettingAttribute(key, value.toString())
                }

                synchronized(settingsLock) {
                    runCatching {
                        if (!settingsFile.exists() && !settingsFile.createNewFile()) {
                            throw IllegalStateException("Failed to create settings file")
                        }

                        val settingsList = newSettings.values.toList()
                        val json = GSON.toJson(settingsList)
                        writeAtomically(settingsFile, json)
                        refreshSettings()
                        EventBus.getDefault().post(SettingsChangeEvent())
                    }.onFailure { e ->
                        Logging.e("SettingBuilder", "Save failed!", e)
                    }
                }
            }
        }
    }

    internal class SettingAttribute(
        var key: String = "",
        var value: String? = null
    )
}