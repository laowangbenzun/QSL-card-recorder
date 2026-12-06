package com.laowangbenzun.qslcard;

public class QslCard {
    public long id;
    public String callsign = "";
    public String band = "";
    public String mode = "";
    public String freq = "";   // 频率，如 14.270（MHz）
    public String category = ""; // 卡片类别：OUR QSL / YOUR QSL / SWL REPORT / EYEBALL QSO
    public long date;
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
}
