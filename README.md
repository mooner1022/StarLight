# <h1 align="center"><img src="./images/logo_transparent.svg" width="100" height="100"/><br>Project StarLight</h1>

<p align="center">
!! Project StarLight is still in development, any bugs can appear !!
</p>

<p align="center">
    <a href="https://developer.android.com"><img src="https://img.shields.io/badge/Android-3DDC84?style=for-the-badge&logo=android&logoColor=white"></a>
    <a href="https://kotlinlang.org/"><img src="https://img.shields.io/badge/Kotlin-0095D5?&style=for-the-badge&logo=kotlin&logoColor=white"></a>
    <a href="./"><img src="https://img.shields.io/github/repo-size/mooner1022/StarLight?&style=for-the-badge"></a>
    <a href="./LICENSE"><img src="https://img.shields.io/github/license/mooner1022/StarLight?&style=for-the-badge"></a>
</p>

<p align="center">
<code>Project StarLight 🌟</code> is a Messenger auto-reply application that supports<br>
a variety of script languages and a plugin platform
</p>

<p align="center">
    ✔ Any PRs are welcome, Watch <a href="https://github.com/mooner1022/StarLight/tree/nightly">nightly</a> branch for recent updates!
</p>

### Screenshots
<p align="center">
    <img src="./images/screenshot_home.png" width="32%" alt="Home dashboard with widgets">
    <img src="./images/screenshot_projects.png" width="32%" alt="Project list">
    <img src="./images/screenshot_ai.png" width="32%" alt="StarLight AI">
    <br>
    <sub>Home · Projects · StarLight AI</sub>
</p>
<p align="center">
    <img src="./images/screenshot_plugins.png" width="32%" alt="Installed plugins">
    <img src="./images/screenshot_editor.png" width="32%" alt="Code editor">
    <img src="./images/screenshot_debugroom.png" width="32%" alt="Debug room">
    <br>
    <sub>Plugins · Code editor · Debug room</sub>
</p>

### Build and test

Use JDK 21 and set `ANDROID_HOME` to your Android SDK directory. With the Android SDK command-line tools on your path, install the SDK packages and run the debug build and unit tests from the repository root:

```sh
sdkmanager "platforms;android-37.0" "build-tools;36.0.0"
./gradlew :app:assembleFullDebug :app:testFullDebugUnitTest
```

On Windows, use `sdkmanager.bat` and `.\gradlew.bat`.

# License
```
Designed and developed by 2021 mooner1022 (Minki Moon)

This program is free software: you can redistribute it and/or modify
it under the terms of the GNU General Public License as published by
the Free Software Foundation, either version 3 of the License, or
any later version.

This program is distributed in the hope that it will be useful,
but WITHOUT ANY WARRANTY; without even the implied warranty of
MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
GNU General Public License for more details.

You should have received a copy of the GNU General Public License
along with this program.  If not, see <http://www.gnu.org/licenses/>.
```
