package dev.migpbor.breu.core.module

import dev.migpbor.breu.modules.clock.ClockModule

/** Allowed: the registry is the one place that knows every module. */
class RegistryUsesModules(private val clock: ClockModule)
