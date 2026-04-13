package com.almalence.opencam.lut;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import javax.microedition.khronos.egl.EGLConfig;
import javax.microedition.khronos.opengles.GL10;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.SurfaceTexture;
import android.opengl.GLSurfaceView;
import android.preference.ListPreference;
import android.preference.Preference;
import android.preference.PreferenceFragment;
import android.preference.SwitchPreference;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.AdapterView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import com.almalence.opencam.ApplicationScreen;
import com.almalence.opencam.Plugin;
import com.almalence.opencam.PluginViewfinder;
import com.almalence.opencam.R;
import com.almalence.opencam.cameracontroller.CameraController;

public class LUTFilterPlugin extends PluginViewfinder implements View.OnClickListener
{
	private static final int REQUEST_IMPORT_LUT = 7413;

	private LutManager lutManager;
	private LutEffect lutEffect;
	private final float[] textureMatrix = new float[16];

	private LinearLayout hudLayout;
	private TextView lutButton;
	private TextView lutNameView;

	public LUTFilterPlugin()
	{
		super("com.almalence.plugins.lutvf", R.xml.preferences_lut, 0, R.drawable.ic_lut, "LUT");
	}

	@Override
	public void onCreate()
	{
		lutManager = new LutManager(ApplicationScreen.getMainContext());
	}

	@Override
	public void onResume()
	{
		if (lutManager == null)
		{
			lutManager = new LutManager(ApplicationScreen.getMainContext());
		}
		else
		{
			lutManager.reload();
		}
		updateHud();
	}

	@Override
	public void onGUICreate()
	{
		clearViews();

		if (!isLutSupported())
		{
			removeHud();
			return;
		}

		if (hudLayout == null)
		{
			createHud();
		}
		else
		{
			removeViewQuick(hudLayout);
		}

		updateHud();
		addView(hudLayout, Plugin.ViewfinderZone.VIEWFINDER_ZONE_BOTTOM_RIGHT);
		refreshPreviewPipeline();
	}

	@Override
	public boolean isGLSurfaceNeeded()
	{
		return isLutSupported() && lutManager != null && lutManager.isPreviewEnabled();
	}

	@Override
	public void onFrameAvailable()
	{
		if (lutManager != null && lutManager.isPreviewEnabled())
		{
			ApplicationScreen.instance.glRequestRender();
		}
	}

	@Override
	public void onGLSurfaceCreated(GL10 gl, EGLConfig config)
	{
		if (lutEffect == null)
		{
			lutEffect = new LutEffect();
			lutEffect.init();
		}
		syncEffect();
	}

	@Override
	public void onGLSurfaceChanged(GL10 gl, int width, int height)
	{
		if (lutEffect != null)
		{
			lutEffect.setViewport(width, height);
		}
	}

	@Override
	public void onGLDrawFrame(GL10 gl)
	{
		SurfaceTexture surfaceTexture = ApplicationScreen.instance.glGetSurfaceTexture();
		int previewTexture = ApplicationScreen.instance.glGetPreviewTexture();
		if (surfaceTexture == null || previewTexture == 0 || lutEffect == null)
		{
			return;
		}

		surfaceTexture.updateTexImage();
		surfaceTexture.getTransformMatrix(textureMatrix);
		lutEffect.draw(previewTexture, textureMatrix, lutManager.isPreviewEnabled());
	}

	@Override
	public void onPause()
	{
		removeHud();
		if (lutEffect != null)
		{
			lutEffect.release();
			lutEffect = null;
		}
	}

	@Override
	public void onDestroy()
	{
		removeHud();
		if (lutEffect != null)
		{
			lutEffect.release();
			lutEffect = null;
		}
	}

	@Override
	public void onPreferenceCreate(final PreferenceFragment preferenceFragment)
	{
		final SwitchPreference enablePreference = (SwitchPreference) preferenceFragment.findPreference(LutManager.PREF_LUT_ENABLED);
		final ListPreference currentPreference = (ListPreference) preferenceFragment.findPreference(LutManager.PREF_CURRENT_LUT);
		final Preference importPreference = preferenceFragment.findPreference("lut_import");
		final Preference managerPreference = preferenceFragment.findPreference("lut_manager");
		final Preference bakePreference = preferenceFragment.findPreference(LutManager.PREF_BAKE_LUT);

		boolean supported = isLutSupported();
		enablePreference.setEnabled(supported);
		currentPreference.setEnabled(supported);
		importPreference.setEnabled(supported);
		managerPreference.setEnabled(supported);
		bakePreference.setEnabled(supported);

		updatePreferenceEntries(currentPreference);
		updatePreferenceSummary(currentPreference);

		importPreference.setOnPreferenceClickListener(new Preference.OnPreferenceClickListener()
		{
			@Override
			public boolean onPreferenceClick(Preference preference)
			{
				launchImportPicker();
				return true;
			}
		});

		managerPreference.setOnPreferenceClickListener(new Preference.OnPreferenceClickListener()
		{
			@Override
			public boolean onPreferenceClick(Preference preference)
			{
				showLutPicker(true);
				return true;
			}
		});

		currentPreference.setOnPreferenceChangeListener(new Preference.OnPreferenceChangeListener()
		{
			@Override
			public boolean onPreferenceChange(Preference preference, Object newValue)
			{
				lutManager.setCurrentLut(String.valueOf(newValue));
				syncEffect();
				updateHud();
				refreshPreviewPipeline();
				updatePreferenceSummary((ListPreference) preference);
				return true;
			}
		});

		enablePreference.setOnPreferenceChangeListener(new Preference.OnPreferenceChangeListener()
		{
			@Override
			public boolean onPreferenceChange(Preference preference, Object newValue)
			{
				lutManager.setEnabled(Boolean.TRUE.equals(newValue));
				syncEffect();
				updateHud();
				refreshPreviewPipeline();
				return true;
			}
		});
	}

	private void updatePreferenceEntries(ListPreference preference)
	{
		List<LutManager.LutItem> items = lutManager.getItems();
		CharSequence[] entries = new CharSequence[items.size() + 1];
		CharSequence[] values = new CharSequence[items.size() + 1];
		entries[0] = ApplicationScreen.getAppResources().getString(R.string.lut_none);
		values[0] = LutManager.LUT_NONE;

		for (int i = 0; i < items.size(); i++)
		{
			entries[i + 1] = items.get(i).displayName;
			values[i + 1] = items.get(i).id;
		}

		preference.setEntries(entries);
		preference.setEntryValues(values);
		preference.setValue(lutManager.getCurrentLutId());
	}

	private void updatePreferenceSummary(ListPreference preference)
	{
		preference.setSummary(lutManager.getCurrentLutName());
	}

	private void createHud()
	{
		Activity activity = ApplicationScreen.instance;
		hudLayout = new LinearLayout(activity);
		hudLayout.setOrientation(LinearLayout.VERTICAL);
		hudLayout.setGravity(Gravity.END);
		hudLayout.setPadding(dp(8), dp(8), dp(8), dp(8));

		lutButton = new TextView(activity);
		lutButton.setText(R.string.lut_title);
		lutButton.setTextColor(Color.WHITE);
		lutButton.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
		lutButton.setGravity(Gravity.CENTER);
		lutButton.setPadding(dp(14), dp(10), dp(14), dp(10));
		lutButton.setBackgroundResource(R.drawable.plugin_lut_chip_bg);
		lutButton.setOnClickListener(this);

		lutNameView = new TextView(activity);
		lutNameView.setTextColor(Color.WHITE);
		lutNameView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
		lutNameView.setGravity(Gravity.CENTER);
		lutNameView.setPadding(dp(12), dp(8), dp(12), dp(8));
		lutNameView.setBackgroundResource(R.drawable.plugin_lut_name_bg);

		hudLayout.addView(lutButton);
		LinearLayout.LayoutParams nameParams = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT,
				LinearLayout.LayoutParams.WRAP_CONTENT);
		nameParams.topMargin = dp(6);
		hudLayout.addView(lutNameView, nameParams);
	}

	private void removeHud()
	{
		if (hudLayout != null)
		{
			removeViewQuick(hudLayout);
		}
	}

	private void updateHud()
	{
		if (lutButton == null || lutNameView == null || lutManager == null)
		{
			return;
		}

		boolean supported = isLutSupported();
		hudLayout.setVisibility(supported ? View.VISIBLE : View.GONE);
		lutButton.setAlpha(lutManager.isPreviewEnabled() ? 1.0f : 0.7f);
		lutNameView.setText(lutManager.getCurrentLutName());
		lutNameView.setVisibility(lutManager.isPreviewEnabled() ? View.VISIBLE : View.GONE);
	}

	private void syncEffect()
	{
		if (lutEffect != null)
		{
			lutEffect.setLut(lutManager.getSelectedLut());
			ApplicationScreen.instance.glRequestRender();
		}
	}

	@Override
	public void onClick(View v)
	{
		if (v == lutButton)
		{
			showLutPicker(false);
		}
	}

	private void showLutPicker(boolean includeImport)
	{
		AlertDialog.Builder builder = new AlertDialog.Builder(ApplicationScreen.instance);
		builder.setTitle(R.string.lut_title);
		final ArrayList<LutListAdapter.Entry> entries = new ArrayList<LutListAdapter.Entry>();
		entries.add(new LutListAdapter.Entry(LutManager.LUT_NONE,
				ApplicationScreen.getAppResources().getString(R.string.lut_none),
				CubeLutParser.createIdentityLut(17, "None"),
				LutManager.LUT_NONE.equals(lutManager.getCurrentLutId()),
				true));

		List<LutManager.LutItem> items = lutManager.getItems();
		for (int i = 0; i < items.size(); i++)
		{
			LutManager.LutItem item = items.get(i);
			entries.add(new LutListAdapter.Entry(item.id, item.displayName, item.lut,
					item.id.equals(lutManager.getCurrentLutId()), item.builtin));
		}

		ListView listView = new ListView(ApplicationScreen.instance);
		listView.setDividerHeight(0);
		listView.setAdapter(new LutListAdapter(ApplicationScreen.instance, entries));
		builder.setView(listView);
		builder.setNegativeButton(android.R.string.cancel, null);
		if (includeImport)
		{
			builder.setNeutralButton(R.string.lut_import, new DialogInterface.OnClickListener()
			{
				@Override
				public void onClick(DialogInterface dialog, int which)
				{
					launchImportPicker();
				}
			});
		}
		final AlertDialog dialog = builder.create();
		listView.setOnItemClickListener(new AdapterView.OnItemClickListener()
		{
			@Override
			public void onItemClick(AdapterView<?> parent, View view, int position, long id)
			{
				LutListAdapter.Entry entry = entries.get(position);
				lutManager.setCurrentLut(entry.id);
				syncEffect();
				updateHud();
				refreshPreviewPipeline();
				dialog.dismiss();
			}
		});
		dialog.show();
	}

	private void launchImportPicker()
	{
		Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
		intent.setType("*/*");
		intent.addCategory(Intent.CATEGORY_OPENABLE);
		intent.addFlags(Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
		intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
		ApplicationScreen.instance.startActivityForResult(Intent.createChooser(intent,
				ApplicationScreen.getAppResources().getString(R.string.lut_import)), REQUEST_IMPORT_LUT);
	}

	@Override
	public void onActivityResult(int requestCode, int resultCode, Intent data)
	{
		if (requestCode != REQUEST_IMPORT_LUT || resultCode != Activity.RESULT_OK || data == null || data.getData() == null)
		{
			return;
		}

		try
		{
			try
			{
				final int permissionFlags = data.getFlags()
						& (Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
				ApplicationScreen.instance.getContentResolver().takePersistableUriPermission(data.getData(), permissionFlags);
			}
			catch (SecurityException e)
			{
				// Some providers don't offer persistable permissions; a local copy is still created below.
			}
			LutManager.LutItem imported = lutManager.importLut(data.getData());
			lutManager.setCurrentLut(imported.id);
			syncEffect();
			updateHud();
			refreshPreviewPipeline();
			Toast.makeText(ApplicationScreen.instance,
					ApplicationScreen.getAppResources().getString(R.string.lut_imported, imported.displayName),
					Toast.LENGTH_SHORT).show();
		}
		catch (IOException e)
		{
			Toast.makeText(ApplicationScreen.instance, e.getMessage(), Toast.LENGTH_LONG).show();
		}
	}

	private int dp(int value)
	{
		float density = ApplicationScreen.getAppResources().getDisplayMetrics().density;
		return (int) (value * density);
	}

	private void refreshPreviewPipeline()
	{
		if (!isLutSupported())
		{
			return;
		}

		boolean previewEnabled = lutManager != null && lutManager.isPreviewEnabled();
		boolean anyGpuPreviewNeeded = ApplicationScreen.getPluginManager().shouldPreviewToGPU();
		if (previewEnabled)
		{
			ApplicationScreen.instance.showOpenGLLayer(3);
			ApplicationScreen.instance.glSetRenderingMode(GLSurfaceView.RENDERMODE_WHEN_DIRTY);
		}
		else if (anyGpuPreviewNeeded)
		{
			ApplicationScreen.instance.showOpenGLLayer(2);
			ApplicationScreen.instance.glSetRenderingMode(GLSurfaceView.RENDERMODE_WHEN_DIRTY);
		}
		else
		{
			ApplicationScreen.instance.hideOpenGLLayer();
			try
			{
				CameraController.stopCameraPreview();
				CameraController.startCameraPreview();
			}
			catch (RuntimeException e)
			{
				// Camera restart can race with lifecycle changes.
			}
		}
	}

	private boolean isLutSupported()
	{
		return CameraController.isUseCamera2() && LutEffect.isSupported(ApplicationScreen.getMainContext());
	}
}
