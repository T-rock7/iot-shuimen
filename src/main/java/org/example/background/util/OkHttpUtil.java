package org.example.background.util;

import java.io.IOException;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;

public class OkHttpUtil {
    private static final OkHttpClient httpClient = new OkHttpClient();

    public static String sendGet(String url) {
        Request request = (new Request.Builder()).url(url).build();
        try {
            Response response = httpClient.newCall(request).execute();
            try {
                if (!response.isSuccessful())
                    throw new IOException("Unexpected code " + response);
                String str = response.body().string();
                if (response != null)
                    response.close();
                return str;
            } catch (Throwable throwable) {
                if (response != null)
                    try {
                        response.close();
                    } catch (Throwable throwable1) {
                        throwable.addSuppressed(throwable1);
                    }
                throw throwable;
            }
        } catch (Exception e) {
            e.printStackTrace();
            return null;
        }
    }
}