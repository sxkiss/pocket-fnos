#!/bin/bash
# 口袋飞牛 - fnOS 启动器（在安卓 APP 内通过 proot 调用）
# proot -R <rootfs> /start-fnos.sh
ROOT=/
cd $ROOT
# 宿主内核太新/太老的服务兼容标记
export CONTAINER=docker
# 核心最小启动集：Web 管理页（nginx:8000）+ 数据库 + trim_main
(
  /usr/trim/nginx/sbin/nginx -c /usr/trim/nginx/conf/nginx.conf 2>&1
) &
# PostgreSQL（fnOS 相册/元数据）
if [ -x /usr/lib/postgresql/15/bin/postgres ]; then
  su postgres -c "/usr/lib/postgresql/15/bin/postgres -D /var/lib/postgresql/15/main -c config_file=/etc/postgresql/15/main/postgresql.conf" &
fi
# trim_main（飞牛主服务）—— 依赖面大，失败不阻塞 Web
sleep 2
[ -x /usr/trim/bin/trim ] && /usr/trim/bin/trim_main &
echo "口袋飞牛核心服务已拉起 (Web: 8000)"
wait
