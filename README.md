# L2Tool

> Texture viewer and replacer for Lineage 2 client packages.

[![License: MIT](https://img.shields.io/badge/License-MIT-yellow.svg)](LICENSE)
[![Java](https://img.shields.io/badge/Java-8u40%2B-orange.svg)](https://www.oracle.com/java/)
[![Build](https://img.shields.io/badge/build-Gradle-02303A.svg)](build.gradle)
[![Fork](https://img.shields.io/badge/forked%20from-acmi%2FL2Tool-blue.svg)](https://github.com/acmi/L2Tool)

> [!NOTE]
> This is a fork of [**acmi/L2Tool**](https://github.com/acmi/L2Tool).

L2Tool reads Lineage 2 Unreal packages (`.utx` and friends), lets you preview the
textures they contain, export them to standard image formats, and replace them with
your own artwork — all from a JavaFX desktop UI or the command line.

![L2Tool Screenshot](images/screenshot.png)

## Features

- 🖼️ **Browse & preview** textures stored in Unreal packages.
- 📤 **Export** textures to common formats (`.dds`, `.tga`, `.bmp`, `.gfx`).
- 🔁 **Replace** in-package textures with your own images.
- 🔧 **Convert** packages from the L2 format to UE2.
- 🎵 Handles additional resources such as OGG audio and GFX (Scaleform) data.
- 💻 GUI and CLI in a single executable jar.

## Supported formats

| Texture format | Exported as |
| -------------- | ----------- |
| DXT1 / DXT3 / DXT5 | `.dds` |
| RGBA8 | `.tga` |
| P8 | `.bmp` |
| G16 | `.bmp` |
| GFX | `.gfx` |

## Requirements

- **Java 8u40** or later (with JavaFX).

## Getting started

Clone the repository and launch the app with the Gradle wrapper:

```bash
git clone <repository-url>
cd l2-replacer
./gradlew run
```

On Windows:

```cmd
gradlew.bat run
```

### Building a runnable jar

```bash
./gradlew jar
```

The packaged jar (with dependencies bundled) is written to `build/libs/`.

## Usage

### GUI

Run `./gradlew run`, then:

1. **Open** a package via the *Package* field.
2. Select a resource and click **View** to preview it, or **Export** to save it.
3. Pick a replacement image with the *File* **Open…** button and click **Replace**.
4. Use **Convert: L2 format to UE2** to migrate an entire package.

### Command line

Invoke the `L2ToolCmd` entry point:

```bash
# Export every texture in a package (or a single named resource)
java -cp build/libs/l2-replacer.jar acmi.l2.clientmod.l2tool.L2ToolCmd \
    -export <package> [resource_name]

# Convert a package from the L2 format to UE2
java -cp build/libs/l2-replacer.jar acmi.l2.clientmod.l2tool.L2ToolCmd \
    -convert <utx> [new_utx]
```

| Command | Description |
| ------- | ----------- |
| `-export pkg <resource_name>` | Export all textures, or a single resource by name. |
| `-convert utx <new_utx>` | Convert a package to the UE2 format. |

## License

Released under the [MIT License](LICENSE). Copyright © 2016 acmi.
