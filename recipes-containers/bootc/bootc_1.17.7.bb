SUMMARY = "Boot and upgrade via container images"
DESCRIPTION = "Transactional, in-place operating system updates using OCI/Docker \
container images. bootc applies the layering model of application containers to \
bootable host systems, with the kernel included in the container image."
HOMEPAGE = "https://bootc-dev.github.io/bootc/"
BUGTRACKER = "https://github.com/bootc-dev/bootc/issues"
LICENSE = "MIT OR Apache-2.0"
LIC_FILES_CHKSUM = " \
    file://LICENSE;md5=4b42642eafa3ac616065d621ec8d9140 \
    file://LICENSE-APACHE;md5=fa818a259cbed7ce8bc2a22d35a464fc \
    file://LICENSE-MIT;md5=b377b220f43d747efdec40d69fcaa69d \
"

# bcvk-qemu is only used by the integration tests, which are not built, but
# cargo needs its manifest to resolve the workspace offline. Keep the revision
# in sync with Cargo.lock.
SRC_URI = " \
    git://github.com/bootc-dev/bootc.git;protocol=https;branch=main;name=bootc;tag=v${PV} \
    git://github.com/bootc-dev/bcvk;protocol=https;branch=main;name=bcvk-qemu;destsuffix=bcvk \
    file://0001-utils-follow-absolute-symlinks-in-have_executable_in.patch \
    file://0002-tmpfiles-follow-absolute-symlinks-in-tmpfiles.d.patch \
"
SRCREV_bootc = "27de8cf007d639078b806018288026ddb8175476"
SRCREV_bcvk-qemu = "2a0176b11751b385806fd3cd184e39aec5a955e9"
SRCREV_FORMAT = "bootc"

require ${BPN}-crates.inc

inherit cargo cargo-update-recipe-crates features_check pkgconfig systemd

REQUIRED_DISTRO_FEATURES = "systemd"

DEPENDS += "glib-2.0 libpcre2 openssl ostree zlib zstd"

# The default features include selinux, so turn them off and list the others.
CARGO_BUILD_FLAGS += "\
    --package bootc \
    --package bootc-initramfs-setup \
    --package system-reinstall-bootc \
    --no-default-features \
    --features install-to-disk,pre-6.15 \
"

PACKAGECONFIG ??= "${@bb.utils.filter('DISTRO_FEATURES', 'selinux', d)}"
# Needs meta-selinux. The bindings are generated with bindgen.
PACKAGECONFIG[selinux] = "--features selinux,,libselinux clang-native"

export LIBCLANG_PATH = "${STAGING_LIBDIR_NATIVE}"
export BINDGEN_EXTRA_CLANG_ARGS = "${HOST_CC_ARCH}${TOOLCHAIN_OPTIONS} --target=${TARGET_SYS}"

do_install() {
    bindir_build=${B}/target/${CARGO_TARGET_SUBDIR}

    install -d ${D}${bindir}
    install -m 0755 $bindir_build/bootc $bindir_build/system-reinstall-bootc ${D}${bindir}

    install -d ${D}${nonarch_libdir}/bootc/bound-images.d \
        ${D}${nonarch_libdir}/bootc/install \
        ${D}${nonarch_libdir}/bootc/kargs.d
    install -m 0755 $bindir_build/bootc-initramfs-setup ${D}${nonarch_libdir}/bootc/initramfs-setup
    ln -s ../../../sysroot/ostree/bootc/storage ${D}${nonarch_libdir}/bootc/storage

    install -d ${D}${systemd_unitdir}/system-generators ${D}${systemd_system_unitdir}
    install -m 0755 ${S}/crates/cli/bootc-generator-stub ${D}${systemd_unitdir}/system-generators/bootc-systemd-generator
    install -m 0644 ${S}/systemd/* ${S}/crates/initramfs/bootc-root-setup.service ${D}${systemd_system_unitdir}
    # Only for Red Hat Subscription Manager and Fedora derivatives
    rm ${D}${systemd_system_unitdir}/bootc-publish-rhsm-facts.service \
        ${D}${systemd_system_unitdir}/bootc-destructive-cleanup.service

    # If the root setup fails, the boot must not continue. The dracut module adds
    # the same link. The unit only runs in an initramfs.
    install -d ${D}${systemd_system_unitdir}/initrd-root-fs.target.requires
    ln -s ../bootc-root-setup.service ${D}${systemd_system_unitdir}/initrd-root-fs.target.requires/

    install -D -m 0755 ${S}/crates/initramfs/dracut/module-setup.sh \
        ${D}${nonarch_libdir}/dracut/modules.d/51bootc/module-setup.sh
}

# Automatic updates reboot the system, so leave it to the image to enable them
SYSTEMD_SERVICE:${PN} = "bootc-fetch-apply-updates.timer"
SYSTEMD_AUTO_ENABLE = "disable"

PACKAGE_BEFORE_PN = "${PN}-dracut ${PN}-initramfs system-reinstall-bootc"

FILES:${PN}-dracut = "${nonarch_libdir}/dracut"
FILES:${PN}-initramfs = "\
    ${nonarch_libdir}/bootc/initramfs-setup \
    ${systemd_system_unitdir}/bootc-root-setup.service \
    ${systemd_system_unitdir}/initrd-root-fs.target.requires \
"
FILES:system-reinstall-bootc = "${bindir}/system-reinstall-bootc"
FILES:${PN} += "\
    ${nonarch_libdir}/bootc \
    ${systemd_system_unitdir} \
    ${systemd_unitdir}/system-generators \
"

# See workspace.metadata.binary-dependencies in Cargo.toml
RDEPENDS:${PN} = "bash composefs coreutils ostree skopeo util-linux zstd"
RDEPENDS:${PN}-dracut = "${PN}-initramfs bash"
# For logically bound images and unified storage
RRECOMMENDS:${PN} = "podman"
RRECOMMENDS:system-reinstall-bootc = "podman"
