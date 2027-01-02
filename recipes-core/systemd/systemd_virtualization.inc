# libvirt acquires systemd enable openssl PACKAGECONFIG
PACKAGECONFIG:append = " openssl"

# bootc installs systemd-boot with bootctl
PACKAGECONFIG:append = "${@bb.utils.contains('DISTRO_FEATURES', 'bootc', ' efi', '', d)}"
