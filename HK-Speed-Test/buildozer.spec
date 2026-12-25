[app]
title = HK Speed Test
package.name = hkspeedtest
package.domain = com.winer
source.dir = .
source.include_exts = py,json,txt
version = 1.0.0
requirements = python3,kivy
orientation = portrait
fullscreen = 0
android.permissions = INTERNET,ACCESS_NETWORK_STATE
android.api = 35
android.accept_sdk_license = True
android.minapi = 26
android.archs = arm64-v8a, armeabi-v7a
android.allow_backup = True
android.private_storage = True
p4a.bootstrap = sdl2
log_level = 2

[buildozer]
log_level = 2
warn_on_root = 1
