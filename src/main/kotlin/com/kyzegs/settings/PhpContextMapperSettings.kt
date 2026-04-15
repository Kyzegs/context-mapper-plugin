package com.kyzegs.settings

import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.components.PersistentStateComponent
import com.intellij.openapi.components.Service
import com.intellij.openapi.components.State
import com.intellij.openapi.components.Storage
import com.intellij.util.xmlb.XmlSerializerUtil
import com.kyzegs.core.NameAndKindMappingRule
import com.kyzegs.core.PrefixNamingMode

@Service(Service.Level.APP)
@State(name = "PhpContextMapperSettings", storages = [Storage("phpContextMapper.xml")])
class PhpContextMapperSettings : PersistentStateComponent<PhpContextMapperSettings.State> {

    class State {
        @JvmField
        var inferRelationships: Boolean = true

        @JvmField
        var prefixNamingModeName: String = PrefixNamingMode.NONE.name

        @JvmField
        var excludedFolderSegmentsText: String = "vendor\nnode_modules\n.git"

        @JvmField
        var includedFolderSegmentsText: String = ""

        @JvmField
        var excludedPathGlobsText: String = ""

        @JvmField
        var includedPathGlobsText: String = ""

        @JvmField
        var includeFqnRegex: String = ""

        @JvmField
        var excludeFqnRegex: String = ""

        @JvmField
        var nameAndKindMappings: MutableList<NameAndKindMappingRule> = mutableListOf()
    }

    private var state = State()

    override fun getState(): State = state

    override fun loadState(loaded: State) {
        XmlSerializerUtil.copyBean(loaded, state)
    }

    fun prefixNamingMode(): PrefixNamingMode =
        runCatching { PrefixNamingMode.valueOf(state.prefixNamingModeName) }
            .getOrDefault(PrefixNamingMode.NONE)

    fun nameAndKindMappingRules(): List<NameAndKindMappingRule> =
        state.nameAndKindMappings.map { it.copyRule() }

    companion object {
        fun getInstance(): PhpContextMapperSettings =
            ApplicationManager.getApplication().getService(PhpContextMapperSettings::class.java)
    }
}
