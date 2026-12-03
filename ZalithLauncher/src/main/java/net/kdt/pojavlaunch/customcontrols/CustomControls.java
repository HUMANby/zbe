package net.kdt.pojavlaunch.customcontrols;

import androidx.annotation.Keep;

import com.movtery.zalithlauncher.ui.subassembly.customcontrols.ControlInfoData;

import net.kdt.pojavlaunch.Tools;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

@Keep
public class CustomControls {
	public int version = 7;
    public float scaledAt;
	public List<ControlData> mControlDataList;
	public List<ControlDrawerData> mDrawerDataList;
	public List<ControlJoystickData> mJoystickDataList;
	public ControlInfoData mControlInfoDataList;

	public CustomControls() {
		this(new ArrayList<>(), new ArrayList<>(), new ArrayList<>(), new ControlInfoData());
	}

	public CustomControls(List<ControlData> mControlDataList, List<ControlDrawerData> mDrawerDataList, List<ControlJoystickData> mJoystickDataList, ControlInfoData mControlInfoDataList) {
		this.mControlDataList = mControlDataList;
		this.mDrawerDataList = mDrawerDataList;
		this.mJoystickDataList = mJoystickDataList;
		this.mControlInfoDataList = mControlInfoDataList;
		this.scaledAt = 100f;
	}

	/**
	 * Repairs a layout that was deserialized from a partial / old / hand-edited file so the rest
	 * of the launcher never has to deal with null lists, null entries or null strings.
	 * Without this a single missing key made the whole layout fail to load ("corrupted controls").
	 */
	public CustomControls normalize() {
		if (mControlDataList == null) mControlDataList = new ArrayList<>();
		if (mDrawerDataList == null) mDrawerDataList = new ArrayList<>();
		if (mJoystickDataList == null) mJoystickDataList = new ArrayList<>();
		if (mControlInfoDataList == null) mControlInfoDataList = new ControlInfoData();
		if (scaledAt <= 0f) scaledAt = 100f;
		// Gson bypasses Kotlin's null-safety, so these "non-null" strings can still be null here.
		Object n = mControlInfoDataList.name, v = mControlInfoDataList.version,
				a = mControlInfoDataList.author, desc = mControlInfoDataList.desc;
		if (n == null) mControlInfoDataList.name = "null";
		if (v == null) mControlInfoDataList.version = "null";
		if (a == null) mControlInfoDataList.author = "null";
		if (desc == null) mControlInfoDataList.desc = "null";

		mControlDataList.removeIf(d -> d == null);
		mJoystickDataList.removeIf(d -> d == null);
		mDrawerDataList.removeIf(d -> d == null || d.properties == null);

		for (ControlData d : mControlDataList) fixControlData(d);
		for (ControlJoystickData d : mJoystickDataList) fixControlData(d);
		for (ControlDrawerData drawer : mDrawerDataList) {
			fixControlData(drawer.properties);
			if (drawer.buttonProperties != null) {
				drawer.buttonProperties.removeIf(b -> b == null);
				for (ControlData b : drawer.buttonProperties) fixControlData(b);
			}
		}
		return this;
	}

	private static void fixControlData(ControlData d) {
		if (d == null) return;
		if (d.name == null) d.name = "";
		if (d.keycodes == null) d.keycodes = new int[]{0, 0, 0, 0};
		if (d.dynamicX == null || d.dynamicX.trim().isEmpty()) d.dynamicX = "0";
		if (d.dynamicY == null || d.dynamicY.trim().isEmpty()) d.dynamicY = "0";
		if (Float.isNaN(d.opacity) || d.opacity < 0f || d.opacity > 1f) d.opacity = 1f;
	}

	public void save(String path) throws IOException {
		//Current version is the V3.2 so the version as to be marked as 8 !
		version = 8;
		Tools.write(path, Tools.GLOBAL_GSON.toJson(this));
	}
}