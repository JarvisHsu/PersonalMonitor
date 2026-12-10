# 本工程 release 默认不混淆（isMinifyEnabled = false），本文件暂无规则。
#
# 如果后续开启 minify，注意：
#  - Room / Compose / Navigation 的 consumer 规则由各自的 AAR 提供，通常无需手写；
#  - 本工程用 org.json 解析备份与模型返回，只按字段名取值、没有反射 POJO，
#    因此不需要 keep 规则；
#  - 用反射访问的只有 androidx 库内部，保持默认 consumer 规则即可。
