# Native dependencies

- **libmorsedec v0.3.2** at `c021674a4a6804e0aa8c3d55ca031375630db808`.
  The `include`, `src`, and `third_party/simde` trees and `COPYING` are taken
  unchanged from the tag. libmorsedec is GPL-3.0-or-later. Its SIMDe headers
  carry their upstream notices and MIT license. [libmorsedec repository](https://github.com/goodspeed34/libmorsedec)
- **FFTW 3.3.10**, in the original upstream source archive. CMake verifies
  SHA-256 `56c932549852cddcfafdab3820b0200c7742675be92179e59e6215b340e26467`
  and builds the single precision library. See `COPYING` inside the archive
  for the GPL terms. [FFTW source archive](https://www.fftw.org/fftw-3.3.10.tar.gz)

## Transcript font

The app bundles the unmodified Liberation Mono Regular 2.1.5 font under the
SIL Open Font License 1.1. The [font license and copyright notices](../app/src/main/assets/liberation-font-license.txt)
are included in the APK. [Liberation Fonts 2.1.5](https://github.com/liberationfonts/liberation-fonts/tree/2.1.5)
