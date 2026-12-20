package com.movn.mcode.v1.onboarding

import com.yugahashimoto.andcode.AndCodeApplication

/** Read-only gate used by the root app to decide whether first-run onboarding is needed. */
fun shouldShowV1Onboarding(progress: V1OnboardingProgress): Boolean = !progress.completed

fun shouldShowV1Onboarding(app: AndCodeApplication): Boolean =
    shouldShowV1Onboarding(V1OnboardingStore(app).read())

