package com.kyzegs.settings

import com.intellij.openapi.options.Configurable
import com.intellij.openapi.options.ConfigurableProvider
import com.intellij.util.PlatformUtils

class PhpContextMapperConfigurableProvider : ConfigurableProvider() {
    override fun canCreateConfigurable(): Boolean = PlatformUtils.isPhpStorm()

    override fun createConfigurable(): Configurable = PhpContextMapperConfigurable()
}
