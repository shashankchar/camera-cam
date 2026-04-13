package com.almalence.opencam.lut;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import android.content.ContentResolver;
import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;
import android.preference.PreferenceManager;
import android.text.TextUtils;

import com.almalence.opencam.R;

public final class LutManager
{
	public static final String PREF_LUT_ENABLED = "lut_enabled";
	public static final String PREF_CURRENT_LUT = "lut_current";
	public static final String PREF_BAKE_LUT = "lut_bake";
	public static final String PREF_LUT_ITEMS = "lut_items";

	public static final String LUT_NONE = "none";
	private static final String BUILTIN_NEUTRAL = "builtin_neutral_rec709";
	private static final String LUT_DIRECTORY = "luts";

	public static final class LutItem
	{
		public final String id;
		public final String displayName;
		public final boolean builtin;
		public final File sourceFile;
		public final CubeLutParser.CubeLut lut;

		LutItem(String id, String displayName, boolean builtin, File sourceFile, CubeLutParser.CubeLut lut)
		{
			this.id = id;
			this.displayName = displayName;
			this.builtin = builtin;
			this.sourceFile = sourceFile;
			this.lut = lut;
		}
	}

	private final Context context;
	private final SharedPreferences preferences;
	private final ArrayList<LutItem> cachedItems = new ArrayList<LutItem>();

	public LutManager(Context context)
	{
		this.context = context.getApplicationContext();
		this.preferences = PreferenceManager.getDefaultSharedPreferences(this.context);
		reload();
	}

	public void reload()
	{
		cachedItems.clear();
		addBuiltin(BUILTIN_NEUTRAL,
				context.getString(R.string.lut_neutral),
				CubeLutParser.createIdentityLut(33, context.getString(R.string.lut_neutral)));

		String persisted = preferences.getString(PREF_LUT_ITEMS, "[]");
		try
		{
			JSONArray array = new JSONArray(TextUtils.isEmpty(persisted) ? "[]" : persisted);
			for (int index = 0; index < array.length(); index++)
			{
				JSONObject object = array.optJSONObject(index);
				if (object == null)
				{
					continue;
				}

				String id = object.optString("id");
				String name = object.optString("name");
				String fileName = object.optString("file");
				if (TextUtils.isEmpty(id) || TextUtils.isEmpty(fileName))
				{
					continue;
				}

				File file = new File(getLutDirectory(), fileName);
				if (!file.exists())
				{
					continue;
				}

				InputStream inputStream = new FileInputStream(file);
				try
				{
					CubeLutParser.CubeLut cubeLut = CubeLutParser.parseCube(inputStream);
					String displayName = TextUtils.isEmpty(name) ? cubeLut.title : name;
					cachedItems.add(new LutItem(id, displayName, false, file, cubeLut));
				}
				finally
				{
					inputStream.close();
				}
			}
		}
		catch (JSONException e)
		{
			preferences.edit().putString(PREF_LUT_ITEMS, "[]").apply();
		}
		catch (IOException e)
		{
			// Broken user LUTs are ignored until the next import or manual cleanup.
		}

		Collections.sort(cachedItems, new Comparator<LutItem>()
		{
			@Override
			public int compare(LutItem left, LutItem right)
			{
				if (left.builtin != right.builtin)
				{
					return left.builtin ? -1 : 1;
				}
				return left.displayName.compareToIgnoreCase(right.displayName);
			}
		});
	}

	public boolean isPreviewEnabled()
	{
		return preferences.getBoolean(PREF_LUT_ENABLED, false) && getSelectedLut() != null;
	}

	public boolean shouldBakeToOutput()
	{
		return preferences.getBoolean(PREF_BAKE_LUT, false) && isPreviewEnabled();
	}

	public void setEnabled(boolean enabled)
	{
		preferences.edit().putBoolean(PREF_LUT_ENABLED, enabled).apply();
	}

	public void setCurrentLut(String id)
	{
		if (TextUtils.isEmpty(id))
		{
			id = LUT_NONE;
		}
		SharedPreferences.Editor editor = preferences.edit();
		editor.putString(PREF_CURRENT_LUT, id);
		editor.putBoolean(PREF_LUT_ENABLED, !LUT_NONE.equals(id));
		editor.apply();
	}

	public String getCurrentLutId()
	{
		return preferences.getString(PREF_CURRENT_LUT, LUT_NONE);
	}

	public String getCurrentLutName()
	{
		if (!isPreviewEnabled())
		{
			return context.getString(R.string.lut_none);
		}
		LutItem item = getItem(getCurrentLutId());
		return item != null ? item.displayName : context.getString(R.string.lut_none);
	}

	public CubeLutParser.CubeLut getSelectedLut()
	{
		String currentId = getCurrentLutId();
		if (LUT_NONE.equals(currentId))
		{
			return null;
		}
		LutItem item = getItem(currentId);
		return item != null ? item.lut : null;
	}

	public List<LutItem> getItems()
	{
		return Collections.unmodifiableList(cachedItems);
	}

	public LutItem getItem(String id)
	{
		for (LutItem item : cachedItems)
		{
			if (item.id.equals(id))
			{
				return item;
			}
		}
		return null;
	}

	public LutItem importLut(Uri uri) throws IOException
	{
		ContentResolver resolver = context.getContentResolver();
		InputStream inputStream = resolver.openInputStream(uri);
		if (inputStream == null)
		{
			throw new IOException("Unable to open the selected LUT.");
		}

		CubeLutParser.CubeLut parsed;
		try
		{
			parsed = CubeLutParser.parseCube(inputStream);
		}
		finally
		{
			inputStream.close();
		}

		String name = parsed.title;
		if (TextUtils.isEmpty(name))
		{
			name = context.getString(R.string.lut_imported_default_name);
		}

		String safeName = buildSafeBaseName(name);
		String id = safeName + "_" + System.currentTimeMillis();
		File outputFile = new File(getLutDirectory(), id + ".cube");
		copyUriToFile(uri, outputFile);

		LutItem item = new LutItem(id, name, false, outputFile, parsed);
		cachedItems.add(item);
		Collections.sort(cachedItems, new Comparator<LutItem>()
		{
			@Override
			public int compare(LutItem left, LutItem right)
			{
				if (left.builtin != right.builtin)
				{
					return left.builtin ? -1 : 1;
				}
				return left.displayName.compareToIgnoreCase(right.displayName);
			}
		});
		persist();
		return item;
	}

	private void addBuiltin(String id, String displayName, CubeLutParser.CubeLut lut)
	{
		cachedItems.add(new LutItem(id, displayName, true, null, lut));
	}

	private File getLutDirectory()
	{
		File directory = new File(context.getFilesDir(), LUT_DIRECTORY);
		if (!directory.exists())
		{
			directory.mkdirs();
		}
		return directory;
	}

	private void persist()
	{
		JSONArray array = new JSONArray();
		for (LutItem item : cachedItems)
		{
			if (item.builtin || item.sourceFile == null)
			{
				continue;
			}

			JSONObject object = new JSONObject();
			try
			{
				object.put("id", item.id);
				object.put("name", item.displayName);
				object.put("file", item.sourceFile.getName());
				array.put(object);
			}
			catch (JSONException e)
			{
				// Skip invalid rows instead of failing the whole settings write.
			}
		}
		preferences.edit().putString(PREF_LUT_ITEMS, array.toString()).apply();
	}

	private void copyUriToFile(Uri uri, File outputFile) throws IOException
	{
		InputStream inputStream = context.getContentResolver().openInputStream(uri);
		if (inputStream == null)
		{
			throw new IOException("Unable to read the selected LUT.");
		}

		FileOutputStream outputStream = new FileOutputStream(outputFile);
		try
		{
			byte[] buffer = new byte[8192];
			int count;
			while ((count = inputStream.read(buffer)) != -1)
			{
				outputStream.write(buffer, 0, count);
			}
		}
		finally
		{
			outputStream.close();
			inputStream.close();
		}
	}

	private static String buildSafeBaseName(String value)
	{
		String normalized = value.toLowerCase(Locale.US).replaceAll("[^a-z0-9]+", "_");
		if (normalized.length() == 0)
		{
			return "lut";
		}
		return normalized;
	}
}
