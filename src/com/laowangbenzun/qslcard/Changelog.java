package com.laowangbenzun.qslcard;

public final class Changelog {

    public static class Entry {
        public final String version;
        public final String date;
        public final String[] items;

        Entry(String version, String date, String[] items) {
            this.version = version;
            this.date = date;
            this.items = items;
        }
    }

    /** 新的在前。 */
    public static final Entry[] ALL = {
            new Entry("1.0", "2026-12-06", new String[]{
                    "首个正式版：来卡、去卡分开管理，本地存储、不联网",
                    "记录呼号、通联日期、波段、模式、频率、卡片类别、对方联系方式、备注",
                    "来卡可保存正反面照片；去卡只按文字提醒寄卡与回卡状态（待寄出 / 待回卡 / 已回卡）",
                    "新增来卡后自动在去卡生成待寄出，收到回卡时状态自动同步",
                    "搜索呼号、备注、类别，并按波段、模式、类别、状态筛选，可按日期或呼号排序",
                    "长按或点「多选」进入批量操作：批量删除、批量改类别、批量改回卡状态",
                    "导出 / 导入备份（zip，内含 CSV 与照片），导出可自选保存位置",
                    "卡片详情查看正反面大图，双指缩放、双击放大",
                    "去卡寄出满 30 天仍未回卡时，启动提醒一次",
                    "设置里可改新建卡片的默认波段、模式、频率；可查看运行日志、更新日志",
                    "首次启动需同意用户协议，可在设置里撤回",
                    "全部数据只保存在本机，不上传任何服务器",
                    "以 GNU GPL v3 许可证开源，关于页注明许可信息"
            })
    };
}
