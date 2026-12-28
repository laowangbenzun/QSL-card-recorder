package com.laowangbenzun.qslcard;

public class QslCard {
    public long id;
    public String callsign = "";
    public String band = "";
    public String mode = "";
    public String freq = "";   // 频率，如 14.270（MHz）
    public String category = ""; // 卡片类别：OUR QSL / YOUR QSL / SWL REPORT / EYEBALL QSO
    public long date;         // 通联日期（UTC 日期，本地零点毫秒）
    public int type;          // 0 = 来卡, 1 = 去卡
    public boolean done;      // 去卡：已收到回卡
    public boolean sent;      // 去卡：已寄出
    public long sentAt;       // 去卡：标记寄出的时间（用于超期提醒）
    public String contactType = ""; // 对方联系方式类型：电话/微信/QQ/邮箱/其他
    public String contact = "";     // 对方联系方式内容
    public String notes = "";
    public String frontPath;  // 正面照片绝对路径
    public String backPath;   // 背面照片绝对路径
    public long created;
    public long updated;

    // 通联（QSO）补充字段：空字符串均表示未填写
    public String timeOn = "";      // UTC 时间 HH:mm（空 = 未填，绝不默认 00:00）
    public String rstSent = "";     // 发出信号报告（如 59 / 599）
    public String rstRcvd = "";     // 收到信号报告（如 59 / -12）
    public String gridsquare = "";  // 对方 Maidenhead 网格（如 OL23AB）
    public String qth = "";         // 对方地点
    public String myCallsign = "";  // 本次通联本方呼号（如 BH6TJU / BH6TJU/P）
    public String myGrid = "";      // 本方网格
    public String submode = "";     // ADIF 子模式（如 USB / LSB）
    public String power = "";       // 发射功率（W，数字字符串）
    public String rig = "";         // 设备名称（电台品牌型号等）
    public String antenna = "";     // 天线名称
}
