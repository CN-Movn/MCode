package com.yugahashimoto.andcode.feature.workspace

import com.yugahashimoto.andcode.runtime.LocalRuntimeStatus

internal fun LocalRuntimeStatus.isTerminal(): Boolean =
    this is LocalRuntimeStatus.Ready ||
        this is LocalRuntimeStatus.Broken ||
        this is LocalRuntimeStatus.NotInstalled ||
        this is LocalRuntimeStatus.UnsupportedAbi
