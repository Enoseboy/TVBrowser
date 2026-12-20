package app.tvbrowser;

import java.io.FileInputStream;
import java.util.List;

/** Desktop JVM smoke test for PinyinDict (no Android needed):
 *
 *    javac -encoding UTF-8 -d /tmp/py app/src/main/java/app/tvbrowser/PinyinDict.java tools/PinyinDictTest.java
 *    java -Dfile.encoding=UTF-8 -Dstdout.encoding=UTF-8 -cp /tmp/py app.tvbrowser.PinyinDictTest app/src/main/assets/pinyin.txt
 */
public class PinyinDictTest {
    public static void main(String[] args) throws Exception {
        long t0 = System.currentTimeMillis();
        PinyinDict d = PinyinDict.load(new FileInputStream(args[0]));
        System.out.println("load ms: " + (System.currentTimeMillis() - t0));
        String[] inputs = {
                "n", "ni", "nih", "nihao", "hao", "zhong", "zhongguo", "xian", "xiaohe",
                "shanghai", "chongqing", "lv", "nv", "woaini", "women", "zho", "fangan",
                "wangluo", "xiazai", "shezhi", "sousuo", "dianshi", "liulanqi",
                "rengongzhineng", "nh", "zg", "bj", "wsm", "dy", "ds", "tv", "abc", "123"
        };
        for (String s : inputs) {
            List<String> c = d.candidates(s);
            System.out.println(s + " (" + c.size() + "): "
                    + String.join(" ", c.subList(0, Math.min(c.size(), 12))));
        }
    }
}
