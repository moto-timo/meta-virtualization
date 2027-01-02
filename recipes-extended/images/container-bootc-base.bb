SUMMARY = "Basic bootable container image"
DESCRIPTION = "A minimal system as an OCI image that includes its kernel and \
initramfs, to be installed and updated with bootc. It uses the composefs \
backend of bootc and systemd-boot."
LICENSE = "MIT"

# Needs in the distro or local.conf:
#   INIT_MANAGER = "systemd"
#   DISTRO_FEATURES:append = " bootc"
#   EFI_PROVIDER = "systemd-boot"
# and a machine that boots with UEFI ("efi" in MACHINE_FEATURES).
#
# Check the image:
#   % podman pull oci:container-bootc-base-latest-oci:latest
#   % podman run --rm <image> bootc container lint
# Install it, as root on a system with bootc:
#   % bootc install to-disk --composefs-backend --bootloader systemd \
#         --filesystem ext4 --source-imgref oci:<dir>:latest /dev/<disk>

IMAGE_FSTYPES = "container oci"
# This container has a real kernel
IMAGE_CONTAINER_NO_DUMMY = "1"

inherit core-image image-oci features_check

REQUIRED_DISTRO_FEATURES = "bootc systemd usrmerge"
REQUIRED_MACHINE_FEATURES = "efi"

# mke2fs and dosfstools are for "bootc install to-disk"
IMAGE_INSTALL = "\
    packagegroup-core-boot \
    bootc \
    dosfstools \
    e2fsprogs-mke2fs \
    kernel-image \
    kernel-modules \
"
IMAGE_LINGUAS = ""
# Only needed for logically bound images
BAD_RECOMMENDATIONS += "podman"

OCI_IMAGE_KERNEL = "1"
OCI_IMAGE_CMD = "/sbin/init"
OCI_IMAGE_STOPSIGNAL = "SIGRTMIN+3"
OCI_IMAGE_LABELS = "containers.bootc=1"

BOOTC_INITRAMFS_IMAGE ?= "bootc-image-initramfs"
BOOTC_INITRAMFS = "${DEPLOY_DIR_IMAGE}/${BOOTC_INITRAMFS_IMAGE}-${MACHINE}.${@d.getVar('INITRAMFS_FSTYPES').split()[0]}"
do_rootfs[depends] += "${BOOTC_INITRAMFS_IMAGE}:do_image_complete"

# bootc copies the kernel and initramfs from the modules directory to the ESP,
# and bootctl installs systemd-boot. /boot of the image has to be empty.
bootc_rootfs_kernel() {
    kver=$(ls ${IMAGE_ROOTFS}${nonarch_libdir}/modules)
    moddir=${IMAGE_ROOTFS}${nonarch_libdir}/modules/$kver
    if [ ! -d "$moddir" ]; then
        bbfatal "Expected one kernel version in ${nonarch_libdir}/modules, found: $kver"
    fi
    mv ${IMAGE_ROOTFS}/boot/${KERNEL_IMAGETYPE}-$kver $moddir/vmlinuz
    install -m 0644 ${BOOTC_INITRAMFS} $moddir/initramfs.img
    rm -rf ${IMAGE_ROOTFS}/boot/*
}

# The root is read-only. /etc and /var are writable and kept over updates.
bootc_rootfs_layout() {
    install -d -m 0755 ${IMAGE_ROOTFS}/sysroot

    # Marks the image as composefs-native
    install -d ${IMAGE_ROOTFS}${nonarch_libdir}/composefs
    touch ${IMAGE_ROOTFS}${nonarch_libdir}/composefs/setup-root-conf.toml

    install -d ${IMAGE_ROOTFS}${nonarch_libdir}/bootc/install
    printf '[install.filesystem.root]\ntype = "ext4"\n' \
        > ${IMAGE_ROOTFS}${nonarch_libdir}/bootc/install/00-${IMAGE_BASENAME}.toml

    # The root is not mounted from fstab
    sed -i '/^\/dev\/root[[:space:]]/d' ${IMAGE_ROOTFS}${sysconfdir}/fstab

    # dnf leaves files here
    rm -rf ${IMAGE_ROOTFS}/run/*

    rm -rf ${IMAGE_ROOTFS}${ROOT_HOME} ${IMAGE_ROOTFS}/home
    ln -s var/home ${IMAGE_ROOTFS}/home
    ln -s var/roothome ${IMAGE_ROOTFS}${ROOT_HOME}
    cat > ${IMAGE_ROOTFS}${nonarch_libdir}/tmpfiles.d/${IMAGE_BASENAME}.conf << EOF
d /var/home 0755 root root -
d /var/roothome 0700 root root -
EOF

    # An installed system keeps its /var, so it does not get changes from a new
    # image. Create the directories at boot instead. Files are left in place, and
    # "bootc container lint" reports them.
    cd ${IMAGE_ROOTFS}
    find var -mindepth 1 -type d -printf '/%p 0%m %U %G\n' | sort | while read path perms; do
        if ! grep -qsE "^[a-zA-Z]\S*\s+$path/?(\s|$)" .${nonarch_libdir}/tmpfiles.d/*.conf; then
            echo "d $path $perms -" >> .${nonarch_libdir}/tmpfiles.d/${IMAGE_BASENAME}.conf
        fi
    done
    find var -mindepth 1 -depth \( -type l -o -type d -empty \) -delete
}

# After all rootfs commands, as some of them need /var
IMAGE_PREPROCESS_COMMAND += "bootc_rootfs_kernel bootc_rootfs_layout"
