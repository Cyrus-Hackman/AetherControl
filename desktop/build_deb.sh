#!/usr/bin/env bash
# Build a fully bundled, offline AetherControl Desktop Server .deb package
# Uses PyInstaller (--onedir) so no system Python or internet access is required on install.
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
VERSION="${1:-1.0.0}"
PKG_NAME="aethercontrol"
ARCH="$(dpkg --print-architecture 2>/dev/null || echo amd64)"
BUILD_ROOT="${SCRIPT_DIR}/build_deb"
PYINSTALLER_WORK="${SCRIPT_DIR}/build_pyinstaller"
PYINSTALLER_DIST="${SCRIPT_DIR}/dist_pyinstaller"
PKG_DIR="${BUILD_ROOT}/${PKG_NAME}_${VERSION}_${ARCH}"
OUT_DIR="${SCRIPT_DIR}/dist"

echo "Building bundled ${PKG_NAME}_${VERSION}_${ARCH}.deb ..."

rm -rf "${BUILD_ROOT}" "${PYINSTALLER_WORK}" "${PYINSTALLER_DIST}"
mkdir -p "${PKG_DIR}/DEBIAN"
mkdir -p "${PKG_DIR}/opt/aethercontrol"
mkdir -p "${PKG_DIR}/usr/local/bin"
mkdir -p "${PKG_DIR}/usr/share/applications"
mkdir -p "${PKG_DIR}/etc/udev/rules.d"
mkdir -p "${OUT_DIR}"

# Build standalone directory bundle with PyInstaller
echo "Running PyInstaller (--onedir)..."
pyinstaller \
    --noconfirm \
    --clean \
    --onedir \
    --name aethercontrol-bin \
    --workpath "${PYINSTALLER_WORK}" \
    --distpath "${PYINSTALLER_DIST}" \
    --specpath "${PYINSTALLER_WORK}" \
    --paths "${SCRIPT_DIR}" \
    --collect-all aether_server \
    --collect-submodules PyQt6 \
    --collect-submodules av \
    --collect-submodules zeroconf \
    --hidden-import qasync \
    --hidden-import msgpack \
    --hidden-import cryptography \
    --hidden-import mss \
    --hidden-import psutil \
    --hidden-import numpy \
    --hidden-import PIL \
    --hidden-import PIL.Image \
    --hidden-import PIL._imaging \
    "${SCRIPT_DIR}/run_server.py"

# Copy bundled application into /opt/aethercontrol
cp -a "${PYINSTALLER_DIST}/aethercontrol-bin/." "${PKG_DIR}/opt/aethercontrol/"

# Launcher wrapper in /usr/local/bin
cat > "${PKG_DIR}/usr/local/bin/aethercontrol" << 'EOF'
#!/usr/bin/env bash
if [ -z "${QT_QPA_PLATFORM:-}" ] && [ -z "${WAYLAND_DISPLAY:-}" ]; then
    export QT_QPA_PLATFORM="xcb"
fi
exec /opt/aethercontrol/aethercontrol-bin "$@"
EOF
chmod 0755 "${PKG_DIR}/usr/local/bin/aethercontrol"

# Desktop menu entry
cat > "${PKG_DIR}/usr/share/applications/aethercontrol.desktop" << 'EOF'
[Desktop Entry]
Version=1.0
Type=Application
Name=AetherControl
GenericName=Remote Control Server
Comment=Android-to-Linux remote control server
Exec=/usr/local/bin/aethercontrol
Icon=network-wireless
Terminal=false
Categories=Network;RemoteAccess;
Keywords=remote;control;android;phone;tablet;gamepad;
StartupNotify=true
EOF
chmod 0644 "${PKG_DIR}/usr/share/applications/aethercontrol.desktop"

# uinput udev rule
cat > "${PKG_DIR}/etc/udev/rules.d/99-aethercontrol.rules" << 'EOF'
# AetherControl - allow input group to access uinput
KERNEL=="uinput", MODE="0660", GROUP="input", OPTIONS+="static_node=uinput"
EOF
chmod 0644 "${PKG_DIR}/etc/udev/rules.d/99-aethercontrol.rules"

INSTALLED_SIZE="$(du -sk "${PKG_DIR}" | awk '{print $1}')"

# DEBIAN/control
cat > "${PKG_DIR}/DEBIAN/control" << EOF
Package: ${PKG_NAME}
Version: ${VERSION}
Section: net
Priority: optional
Architecture: ${ARCH}
Installed-Size: ${INSTALLED_SIZE}
Maintainer: Cyrus-Hackman <https://github.com/Cyrus-Hackman/AetherControl>
Depends: libc6, udev, libdbus-1-3, libgl1, libxkbcommon-x11-0, libegl1, libfontconfig1, libxcb-cursor0 | libxcb-icccm4, libxcb-xinerama0, libxcb-keysyms1, libxcb-shape0, libxcb-randr0, libxcb-render-util0, xdotool
Description: AetherControl Remote Desktop & Gamepad Server (Standalone)
 Turn your Android smartphone or tablet into a wireless touchpad, keyboard,
 Xbox-compatible gamepad (with .mlo layout support), screen share client,
 media remote, clipboard sync, and file transfer tool over LAN.
 Fully bundled with Python and all dependencies for offline installation.
EOF

# DEBIAN/postinst (offline — no pip install required)
cat > "${PKG_DIR}/DEBIAN/postinst" << 'EOF'
#!/usr/bin/env bash
set -e

if [ "$1" = "configure" ]; then
    # Reload udev rules for /dev/uinput access
    if command -v udevadm >/dev/null 2>&1; then
        udevadm control --reload-rules || true
        udevadm trigger || true
    fi

    if command -v update-desktop-database >/dev/null 2>&1; then
        update-desktop-database /usr/share/applications 2>/dev/null || true
    fi

    echo "AetherControl installed (standalone bundle)."
    echo "Ensure your user is in the 'input' group for gamepad/mouse/keyboard control:"
    echo "  sudo usermod -aG input \$USER  (then log out and back in)"
fi
EOF
chmod 0755 "${PKG_DIR}/DEBIAN/postinst"

# Build the .deb archive
DEB_PATH="${OUT_DIR}/${PKG_NAME}_${VERSION}_${ARCH}.deb"
dpkg-deb --build --root-owner-group "${PKG_DIR}" "${DEB_PATH}"
rm -rf "${BUILD_ROOT}" "${PYINSTALLER_WORK}" "${PYINSTALLER_DIST}"

echo "Built: ${DEB_PATH} ($(du -h "${DEB_PATH}" | awk '{print $1}'))"
