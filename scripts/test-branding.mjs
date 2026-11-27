import assert from 'node:assert/strict';
import { createHash } from 'node:crypto';
import { readFileSync, readdirSync } from 'node:fs';
import { fileURLToPath } from 'node:url';
import path from 'node:path';
import test from 'node:test';

const root = fileURLToPath(new URL('../', import.meta.url));
const read = (name) => readFileSync(path.join(root, name), 'utf8');
const gradle = read('app/build.gradle.kts');
const config = read('buildSrc/src/main/kotlin/ProjectConfig.kt');

test('display brand is VOTandTube without renaming Android namespaces', () => {
  assert.match(config, /VOT_APP_NAME = "VOTandTube"/);
  assert.match(config, /NEWPIPE_APPLICATION_ID_OLD = "org.schabi.newpipe"/);
  assert.match(gradle, /release \{[\s\S]*?applicationIdSuffix = "\.vot"/);
  assert.doesNotMatch(gradle, /resValue\("string", "app_name", "NewPipe/);
  assert.match(read('shared/build.gradle.kts'), /APP_NAME = "\$VOT_APP_NAME"/);
});

test('production OAuth ID and callback components stay registered to the same client', () => {
  assert.match(read('gradle.properties'), /^votYandexReleaseClientId=2aef75bca12c4395a2ed3858896e008c$/m);
  const manifest = read('app/src/main/AndroidManifest.xml');
  assert.match(manifest, /yx\$\{YANDEX_CLIENT_ID\}\.oauth\.yandex\.ru/);
  assert.match(manifest, /android:path="\/auth\/finish"/);
  assert.match(manifest, /android:scheme="yx\$\{YANDEX_CLIENT_ID\}"/);
  assert.match(manifest, /\.player\.vot\.VotOAuthCallbackActivity/);
  assert.match(gradle, /if \(releaseSigningConfigured\) signingConfig = signingConfigs.getByName\("votRelease"\)/);
});

test('all Android user-facing resources drop legacy VOT branding and startup warning', () => {
  const resourceRoot = path.join(root, 'app/src/main/res');
  for (const directory of readdirSync(resourceRoot, { withFileTypes: true }).filter((entry) => entry.isDirectory() && entry.name.startsWith('values')).map((entry) => entry.name)) {
    for (const file of readdirSync(path.join(resourceRoot, directory)).filter((name) => name.endsWith('.xml'))) {
      const contents = read(`app/src/main/res/${directory}/${file}`);
      assert.doesNotMatch(contents, /NewPipe VOT|Voxora|name="kao_/, `${directory}/${file}`);
    }
  }
  assert.doesNotMatch(read('app/src/main/java/org/schabi/newpipe/MainActivity.java'), /showKeepAndroidDialog|keepandroidopen/);
  for (const locale of ['values', 'values-ru']) {
    assert.match(read(`app/src/main/res/${locale}/strings.xml`), /name="notification_channel_name">[^<]*VOTandTube/);
    assert.match(read(`app/src/main/res/${locale}/vot_strings.xml`), /name="vot_login_share_label">VOTandTube:/);
  }
});

test('launcher, splash and monochrome icons use the new artwork', () => {
  assert.match(read('app/src/main/AndroidManifest.xml'), /android:icon="@mipmap\/voxora_launcher"/);
  assert.match(read('app/src/main/res/mipmap-anydpi-v26/voxora_launcher.xml'), /monochrome.*voxora_monochrome/);
  assert.match(read('app/src/main/res/values-v31/voxora_splash.xml'), /windowSplashScreenAnimatedIcon">@drawable\/voxora_mark/);
});

test('brand text and accents remain readable in light and dark themes', () => {
  const luminance = (hex) => {
    const channels = hex.match(/../g).map((channel) => parseInt(channel, 16) / 255);
    const linear = channels.map((v) => v <= 0.04045 ? v / 12.92 : ((v + 0.055) / 1.055) ** 2.4);
    return linear[0] * 0.2126 + linear[1] * 0.7152 + linear[2] * 0.0722;
  };
  for (const [foreground, background] of [['FFFFFF', '176D70'], ['FFFFFF', '164E52'], ['00696C', 'F4F7F5'], ['89E3CE', '131D1E']]) {
    const levels = [luminance(foreground), luminance(background)].sort((a, b) => a - b);
    assert.ok((levels[1] + 0.05) / (levels[0] + 0.05) >= 4.5, `${foreground} on ${background}`);
  }
});

test('fork cannot opt into the upstream APK update feed', () => {
  assert.match(read('app/src/main/java/org/schabi/newpipe/util/ReleaseVersionUtil.kt'), /app.packageName != "org.schabi.newpipe"/);
  assert.match(read('shared/src/androidMain/kotlin/net/newpipe/app/platform/AndroidBuildInfo.kt'), /context.packageName != "org.schabi.newpipe"/);
});

test('release preserves Yandex SDK Parcelable creator ownership', () => {
  const rules = read('app/proguard-rules.pro');
  assert.match(rules, /-keepattributes InnerClasses,EnclosingMethod/);
  assert.ok(rules.includes('-keep class com.yandex.authsdk.** implements android.os.Parcelable { *; }'));
  assert.ok(rules.includes('-keep class com.yandex.authsdk.** implements android.os.Parcelable$Creator { *; }'));
});

test('translation asset matches the tested multi-service bundle and preserves attribution', () => {
  const engine = readFileSync(path.join(root, 'vot-android/src/main/assets/vot/engine.js'));
  assert.equal(createHash('sha256').update(engine).digest('hex'), 'a38364fceaae223c52547117022b5f4ae86273db9ecc3428771010f8358c6aa0');
  assert.equal(read('shared/src/commonMain/composeResources/files/VOT-LICENSE.txt').replaceAll('\r\n', '\n').trimEnd(), read('vot-engine/LICENSE').replaceAll('\r\n', '\n').trimEnd());
  assert.match(read('shared/src/commonMain/composeResources/values/voxora.xml'), /NewPipe \(GPL-3.0-or-later\)/);
});

test('sync matches the tested 1029 implementation and retains the indexed MP3 source', () => {
  for (const [file, expected] of [
    ['vot-android/src/main/java/org/schabi/newpipe/vot/VotPlaybackSynchronizer.kt', '44ed22d3e9a5804f97c80d72d55341166f7eab7ba18b1119a9cbabaf95d54a90'],
    ['app/src/main/java/org/schabi/newpipe/player/vot/VotAudioPlayerControl.kt', 'd051ab319821abf8b9d7132a20dd340ce7d711feebee33c45bf446e10ff06186'],
    ['app/src/main/java/org/schabi/newpipe/player/vot/VotAudioMediaSource.kt', '86aa188364ae41a1f94afc534fc3b972dcb06eb1db9a9f690f6fc979e08a2a78'],
  ]) {
    assert.equal(createHash('sha256').update(readFileSync(path.join(root, file))).digest('hex'), expected);
  }
});

test('API proxy cannot replace the returned MP3 address or redirect to a different API', () => {
  const controller = read('app/src/main/java/org/schabi/newpipe/player/vot/VotPlayerController.kt');
  assert.match(controller, /audio\.setMediaItem\(MediaItem\.fromUri\(url\)\)/);
  assert.doesNotMatch(controller, /translatedAudioUrl|audio-proxy/);
  const engine = read('vot-android/src/main/java/org/schabi/newpipe/vot/VotEngine.kt');
  assert.match(engine, /\.followRedirects\(false\)/);
  assert.match(engine, /\.followSslRedirects\(false\)/);
  assert.match(engine, /\.cache\(null\)/);
  assert.match(engine, /\.put\("apiBaseUrl", endpoint\.baseUrl\)/);
  assert.match(controller, /VotTranslationKey\(id, language, video.targetLanguage, nextOptions.lively, endpoint.baseUrl\)/);
});
