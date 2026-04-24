package com.kyzegs.settings

import com.intellij.openapi.options.Configurable
import com.intellij.openapi.options.ConfigurableProvider

class PhpContextMapperConfigurableProvider : ConfigurableProvider() {
    override fun canCreateConfigurable(): Boolean = true

    override fun createConfigurable(): Configurable = PhpContextMapperConfigurable()
}
