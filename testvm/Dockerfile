FROM debian:bookworm-slim
ENV DEBIAN_FRONTEND=noninteractive
RUN sed -i 's|deb.debian.org|mirrors.aliyun.com|g' /etc/apt/sources.list.d/debian.sources 2>/dev/null || \
    sed -i 's|deb.debian.org|mirrors.aliyun.com|g' /etc/apt/sources.list
RUN apt-get update && apt-get install -y --no-install-recommends \
    qemu-system-arm qemu-efi-aarch64 qemu-utils \
    parted dosfstools e2fsprogs util-linux kmod \
    grub-efi-arm64-bin grub2-common ca-certificates \
    && rm -rf /var/lib/apt/lists/*
WORKDIR /work
