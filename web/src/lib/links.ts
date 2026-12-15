export const REPO_URL = 'https://github.com/Pixelrick420/Papyrus';
export const RELEASES_URL = `${REPO_URL}/releases`;
export const LATEST_RELEASE_URL = `${REPO_URL}/releases/latest`;
export const APPTEKA_URL = 'https://appteka.store/app/7c8r349082';

/** Stable asset names; `releases/latest/download/<name>` always resolves to the newest release. */
export const apkUrl = (name: string) => `${LATEST_RELEASE_URL}/download/${name}`;

export const apks = [
  {
    file: 'app-arm64-v8a-release.apk',
    label: 'arm64-v8a',
    hint: 'Most phones',
    recommended: true,
  },
  {
    file: 'app-armeabi-v7a-release.apk',
    label: 'armeabi-v7a',
    hint: 'Older 32-bit ARM phones',
    recommended: false,
  },
  {
    file: 'app-universal-release.apk',
    label: 'Universal',
    hint: 'Unsure, or an x86_64 device',
    recommended: false,
  },
];
