package fun.kirari.hanako.platform.capture.shizuku;

import android.os.ParcelFileDescriptor;

interface IShizukuShellService {
    ParcelFileDescriptor capture();
}
