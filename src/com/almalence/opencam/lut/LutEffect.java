package com.almalence.opencam.lut;

import android.app.ActivityManager;
import android.content.Context;
import android.os.Build;

public final class LutEffect
{
	private final LutShaderProgram shaderProgram = new LutShaderProgram();
	private CubeLutParser.CubeLut currentLut;
	private boolean initialized;
	private int viewportWidth;
	private int viewportHeight;

	public static boolean isSupported(Context context)
	{
		if (Build.VERSION.SDK_INT < Build.VERSION_CODES.JELLY_BEAN_MR2)
		{
			return false;
		}

		ActivityManager activityManager = (ActivityManager) context.getSystemService(Context.ACTIVITY_SERVICE);
		if (activityManager == null)
		{
			return false;
		}
		return activityManager.getDeviceConfigurationInfo().reqGlEsVersion >= 0x30000;
	}

	public void init()
	{
		if (initialized)
		{
			return;
		}
		shaderProgram.init();
		initialized = true;
	}

	public void setLut(CubeLutParser.CubeLut lut)
	{
		currentLut = lut;
		if (initialized)
		{
			shaderProgram.setLut(lut);
		}
	}

	public void draw(int textureId, float[] textureMatrix, boolean enabled)
	{
		if (!initialized)
		{
			init();
			if (currentLut != null)
			{
				shaderProgram.setLut(currentLut);
			}
		}
		shaderProgram.setViewport(viewportWidth, viewportHeight);
		shaderProgram.draw(textureId, textureMatrix, enabled);
	}

	public void setViewport(int width, int height)
	{
		viewportWidth = width;
		viewportHeight = height;
	}

	public void release()
	{
		if (initialized)
		{
			shaderProgram.release();
		}
		initialized = false;
		currentLut = null;
	}
}
