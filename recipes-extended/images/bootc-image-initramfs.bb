SUMMARY = "Initramfs for bootc images"
DESCRIPTION = "systemd based initramfs that finds the root partition and sets up \
the composefs root of the bootc deployment."
LICENSE = "MIT"

inherit core-image features_check

REQUIRED_DISTRO_FEATURES = "bootc systemd"

# systemd-extra-utils has systemd-gpt-auto-generator, which finds the root
# partition by its type, as bootc installs no root= argument with systemd-boot.
PACKAGE_INSTALL = "\
    base-passwd \
    bootc-initramfs \
    e2fsprogs-e2fsck \
    os-release-initrd \
    systemd-extra-utils \
    systemd-initramfs \
    ${VIRTUAL-RUNTIME_base-utils} \
"

IMAGE_FEATURES = ""
IMAGE_LINGUAS = ""
NO_RECOMMENDATIONS = "1"

# Don't allow the initramfs to contain a kernel
PACKAGE_EXCLUDE = "kernel-image-*"

IMAGE_NAME_SUFFIX ?= ""
IMAGE_FSTYPES = "${INITRAMFS_FSTYPES}"
IMAGE_ROOTFS_SIZE = "8192"
IMAGE_ROOTFS_EXTRA_SPACE = "0"
