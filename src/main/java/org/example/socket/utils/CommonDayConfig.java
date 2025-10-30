package  org.example.socket.utils;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import org.springframework.stereotype.Component;

@Component
public class CommonDayConfig {
    public static final String electric0 = "127.0.0.1";

    public static final String electric1 = "10.29.16.202";

    public static final String electric2 = "10.29.16.244";

    public int[] sendElectricMessage(String ip, int fn) {
        SimpleDateFormat dateFormat = new SimpleDateFormat("yy-MM-dd");
        Date date = new Date();
        Calendar calendar = Calendar.getInstance();
        calendar.setTime(date);
        calendar.add(5, -1);
        Date yesterday = calendar.getTime();
        String[] split = dateFormat.format(yesterday).split("-");
        int[] arr = new int[23];
        arr[0] = 104;
        arr[1] = 0;
        arr[2] = 0;
        arr[3] = 0;
        arr[4] = 0;
        arr[5] = 104;
        arr[6] = 75;
        arr[7] = 34;
        arr[8] = 32;
        arr[9] = 254;
        arr[10] = 82;
        arr[11] = 0;
        arr[12] = 13;
        arr[13] = 112;
        arr[14] = 255;
        arr[15] = 0;
        arr[16] = 0;
        arr[17] = 0;
        arr[18] = Integer.parseInt(split[2], 16);
        arr[19] = Integer.parseInt(split[1], 16);
        arr[20] = Integer.parseInt(split[0], 16);
        arr[21] = 0;
        arr[22] = 22;
        getAddress(arr, ip, fn);
        getCSAndLength(arr);
        return arr;
    }

    public void getAddress(int[] arr, String ip, int fn) {
        switch (ip) {
            case "10.29.16.202":
                arr[7] = 34;
                arr[8] = 32;
                arr[9] = 254;
                arr[10] = 82;
                arr[11] = 0;
                break;
            case "10.29.16.244":
                arr[7] = 34;
                arr[8] = 32;
                arr[9] = 253;
                arr[10] = 82;
                arr[11] = 0;
                break;
        }
        if (fn % 8 == 0) {
            arr[16] = get8421(8);
            arr[17] = fn / 8 - 1;
        } else {
            arr[16] = get8421(fn - fn / 8 * 8);
            arr[17] = fn / 8;
        }
    }

    public int get8421(int DT1) {
        int dt = 0;
        switch (DT1) {
            case 1:
                dt = 1;
                break;
            case 2:
                dt = 2;
                break;
            case 3:
                dt = 4;
                break;
            case 4:
                dt = 8;
                break;
            case 5:
                dt = 16;
                break;
            case 6:
                dt = 32;
                break;
            case 7:
                dt = 64;
                break;
            case 8:
                dt = 128;
                break;
        }
        return dt;
    }

    public void getCSAndLength(int[] arr) {
        arr[1] = Integer.parseInt(Integer.toHexString(Integer.parseInt(Integer.toBinaryString(arr.length - 8) + "10", 2)), 16);
        arr[3] = arr[1];
        for (int i = 6; i < arr.length - 2; i++)
            arr[arr.length - 2] = arr[arr.length - 2] + arr[i];
        if (arr[arr.length - 2] > 255) {
            String s = Integer.toHexString(arr[arr.length - 2]);
            arr[arr.length - 2] = Integer.parseInt(s.substring(s.length() - 2, s.length()), 16);
        }
    }

    public int[] sendElectricMessage10(String ip, int fn, int i) {
        SimpleDateFormat dateFormat = new SimpleDateFormat("yy-MM-dd");
        Date date = new Date();
        Calendar calendar = Calendar.getInstance();
        calendar.setTime(date);
        calendar.add(5, -i);
        Date yesterday = calendar.getTime();
        String[] split = dateFormat.format(yesterday).split("-");
        int[] arr = new int[23];
        arr[0] = 104;
        arr[1] = 0;
        arr[2] = 0;
        arr[3] = 0;
        arr[4] = 0;
        arr[5] = 104;
        arr[6] = 75;
        arr[7] = 34;
        arr[8] = 32;
        arr[9] = 254;
        arr[10] = 82;
        arr[11] = 0;
        arr[12] = 13;
        arr[13] = 112;
        arr[14] = 255;
        arr[15] = 0;
        arr[16] = 0;
        arr[17] = 0;
        arr[18] = Integer.parseInt(split[2], 16);
        arr[19] = Integer.parseInt(split[1], 16);
        arr[20] = Integer.parseInt(split[0], 16);
        arr[21] = 0;
        arr[22] = 22;
        getAddress(arr, ip, fn);
        getCSAndLength(arr);
        return arr;
    }
}
