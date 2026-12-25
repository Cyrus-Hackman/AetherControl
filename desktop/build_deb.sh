#!/usr/bin/env bash
# Build AetherControl Desktop Server .deb package
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
VERSION="${1:-1.0.0}"
PKG_NAME="aethercontrol"
ARCH="all"
BUILD_ROOT="${SCRIPT_DIR}/build_deb"
PKG_DIR="${BUILD_ROOT}/${PKG_NAME}_${VERSION}_${ARCH}"
OUT_DIR="${SCRIPT_DIR}/dist"

echo "Building ${PKG_NAME}_${VERSION}_${ARCH}.deb ..."

rm -rf "${BUILD_ROOT}"
mkdir -p "${PKG_DIR}/DEBIAN"
mkdir -p "${PKG_DIR}/opt/aethercontrol"
mkdir -p "${PKG_DIR}/usr/local/bin"
mkdir -p "${PKG_DIR}/usr/share/applications"
mkdir -p "${PKG_DIR}/etc/udev/rules.d"
mkdir -p "${OUT_DIR}"

# Copy application source
cp -r "${SCRIPT_DIR}/aether_server" "${PKG_DIR}/opt/aethercontrol/"
cp "${SCRIPT_DIR}/requirements.txt" "${PKG_DIR}/opt/aethercontrol/"
cp "${SCRIPT_DIR}/setup.py" "${PKG_DIR}/opt/aethercontrol/"
find "${PKG_DIR}/opt/aethercontrol" -name "__pycache__" -type d -exec rm -rf {} + 2>/dev/null || true

# Launcher binary
cat > "${PKG_DIR}/usr/local/bin/aethercontrol" << 'EOF'
#!/usr/bin/env bash
export QT_QPA_PLATFORM="${QT_QPA_PLATFORM:-xcb}"
VENV_PY="/opt/aethercontrol/venv/bin/python"
if [ -x "${VENV_PY}" ]; then
    exec "${VENV_PY}" -m aether_server.main "$@"
fi
exec python3 -m aether_server.main "$@"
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

# DEBIAN/control
cat > "${PKG_DIR}/DEBIAN/control" << EOF
Package: ${PKG_NAME}
Version: ${VERSION}
Section: net
Priority: optional
Architecture: ${ARCH}
Maintainer: Cyrus-Hackman <https://github.com/Cyrus-Hackman/AetherControl>
Depends: python3 (>= 3.11), python3-pip, python3-venv, udev, libdbus-1-3, libgl1, libxkbcommon-x11-0, xdotool
Description: AetherControl Remote Desktop & Gamepad Server
 Turn your Android smartphone or tablet into a wireless touchpad, keyboard,
 Xbox-compatible gamepad (with .mlo layout support), screen share client,
 media remote, clipboard sync, and file transfer tool over LAN.
EOF

# DEBIAN/postinst
cat > "${PKG_DIR}/DEBIAN/postinst" << 'EOF'
#!/usr/bin/env bash
set -e

if [ "$1" = "configure" ]; then
    # Reload udev rules for /dev/uinput access
    if command -v udevadm >/dev/null 2>&1; then
        udevadm control --reload-rules || true
        udevadm trigger || true
    fi

    # Create isolated Python virtual environment and install dependencies
    if [ ! -d /opt/aethercontrol/venv ]; then
        python3 -m venv --system-site-packages /opt/aethercontrol/venv || true
    fi
    if [ -x /opt/aethercontrol/venv/bin/pip ]; then
        /opt/aethercontrol/venv/bin/pip install --upgrade pip --quiet || true
        /opt/aethercontrol/venv/bin/pip install -r /opt/aethercontrol/requirements.txt --quiet || \
            echo "WARNING: Could not install all Python dependencies automatically. Run: sudo /opt/aethercontrol/venv/bin/pip install -r /opt/aethercontrol/requirements.txt"
        /opt/aethercontrol/venv/bin/pip install -e /opt/aethercontrol --no-deps --quiet || true
    fi

    if command -v update-desktop-database >/dev/null 2>&1; then
        update-desktop-database /usr/share/applications 2>/dev/null || true
    fi

    echo "AetherControl installed."
    echo "Ensure your user is in the 'input' group for gamepad/mouse/keyboard control:"
    echo "  sudo usermod -aG input \$USER  (then log out and back in)"
fi
EOF
chmod 0755 "${PKG_DIR}/DEBIAN/postinst"

# DEBIAN/prerm
cat > "${PKG_DIR}/DEBIAN/prerm" << 'EOF'
#!/usr/bin/env bash
set -e
if [ "$1" = "remove" ] || [ "$1" = "purge" ]; then
    rm -rf /opt/aethercontrol/venv
fi
EOF
chmod 0755 "${PKG_DIR}/DEBIAN/prerm"

# Build the .deb archive
DEB_PATH="${OUT_DIR}/${PKG_NAME}_${VERSION}_${ARCH}.deb"
dpkg-deb --build --root-owner-group "${PKG_DIR}" "${DEB_PATH}"
rm -rf "${BUILD_ROOT}"

echo "Built: ${DEB_PATH}"
