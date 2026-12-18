package netclean;

/**
 * 可在网络线程、把消息交给原 NetListener 之前丢弃数据包的过滤器。
 * 唯一实现是 PopupFilter。AI 注意：shouldDrop() 运行在 ArcNet 网络线程，不能碰 UI、
 * 不能调用 Packet.handled()，只能读取 DATA 字节；返回 true 表示整包丢弃。
 */
interface PacketDropFilter{
    boolean shouldDrop(Object packet);

    int blockedCount();

    String mode();
}
