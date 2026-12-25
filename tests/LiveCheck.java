import com.miftah.keyboard.ReleaseInfo;
import java.nio.file.*;

/** Feeds the LIVE GitHub payload through the real rules. installedCode is passed as an argument. */
public class LiveCheck {
    public static void main(String[] a) throws Exception {
        String json = new String(Files.readAllBytes(Paths.get(a[0])), "UTF-8");
        int installed = Integer.parseInt(a[1]);
        ReleaseInfo info = ReleaseInfo.parse(json);
        System.out.println("parsed: " + (info != null));
        if (info != null) {
            System.out.println("tag: " + info.tag);
            System.out.println("asset: " + info.assetName);
            System.out.println("url ok: " + info.assetUrlOk());
            System.out.println("versionCode in body: " + info.versionCode());
        }
        System.out.println("usable(installed=" + installed + "): " + ReleaseInfo.usable(json, installed));
    }
}
