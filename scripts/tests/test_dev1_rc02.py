"""Guard dev1-only playback contracts when importing an upstream media release."""

import io
import unittest
import zipfile

from test_stable_media import MEDIA, NEXT, artifact


class Dev1MediaTest(unittest.TestCase):
    def test_danmaku_effects_are_packaged(self):
        aar = artifact("androidx.media3", "media3-ui-danmaku", MEDIA)
        prefix = "androidx/media3/ui/danmaku/"
        with zipfile.ZipFile(aar) as package, zipfile.ZipFile(io.BytesIO(package.read("classes.jar"))) as jar:
            self.assertTrue(b"sanitizePrismMask" in jar.read(prefix + "DanmakuConfig.class"), "Missing prism mask API")
            builder = jar.read(prefix + "DanmakuConfig$Builder.class")
            self.assertIn(b"setPrismRandom", builder)
            self.assertIn(b"setPrismEffectMask", builder)
            self.assertIn(prefix + "PrismDanmakuRenderer.class", jar.namelist())
            self.assertIn(prefix + "SpecialDanmakuMotion.class", jar.namelist())

    def test_native_audio_log_tap_has_a_producer(self):
        aar = artifact("io.github.anilbeesetti", "nextlib-media3ext", NEXT)
        with zipfile.ZipFile(aar) as package:
            for abi in ("arm64-v8a", "armeabi-v7a"):
                with self.subTest(abi=abi):
                    lib = package.read(f"jni/{abi}/libmedia3ext.so")
                    self.assertTrue(b"av3a-stats win=" in lib, f"NativeAudioLogTap missing producer: {abi}")

