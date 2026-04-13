package com.almalence.opencam.lut;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;

import android.graphics.Bitmap;
import android.graphics.Bitmap.Config;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Shader;

public final class CpuLutApplier
{
	private CpuLutApplier()
	{
	}

	public static boolean applyLutToJpegFile(File file, CubeLutParser.CubeLut lut, int jpegQuality) throws IOException
	{
		if (file == null || lut == null || !file.exists())
		{
			return false;
		}

		Bitmap bitmap = BitmapFactory.decodeFile(file.getAbsolutePath());
		if (bitmap == null)
		{
			return false;
		}

		Bitmap graded = applyLut(bitmap, lut);
		FileOutputStream outputStream = new FileOutputStream(file, false);
		try
		{
			graded.compress(Bitmap.CompressFormat.JPEG, jpegQuality, outputStream);
		}
		finally
		{
			outputStream.close();
			if (graded != bitmap)
			{
				graded.recycle();
			}
			bitmap.recycle();
		}
		return true;
	}

	public static Bitmap createPreviewBitmap(CubeLutParser.CubeLut lut, int width, int height)
	{
		Bitmap source = Bitmap.createBitmap(width, height, Config.ARGB_8888);
		Canvas canvas = new Canvas(source);

		Paint gradientPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
		gradientPaint.setShader(new LinearGradient(0, 0, width, height,
				new int[] {
						Color.rgb(18, 18, 18),
						Color.rgb(64, 84, 160),
						Color.rgb(212, 176, 86),
						Color.rgb(245, 245, 245) },
				null, Shader.TileMode.CLAMP));
		canvas.drawRect(0, 0, width, height, gradientPaint);

		Paint stripePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
		stripePaint.setAlpha(90);
		for (int index = 0; index < 6; index++)
		{
			int left = index * width / 6;
			stripePaint.setColor(Color.HSVToColor(new float[] { index * 48.0f, 0.45f, 1.0f }));
			canvas.drawRect(left, height * 2 / 3, left + width / 6, height, stripePaint);
		}

		if (lut == null)
		{
			return source;
		}

		Bitmap graded = applyLut(source, lut);
		source.recycle();
		return graded;
	}

	public static Bitmap applyLut(Bitmap bitmap, CubeLutParser.CubeLut lut)
	{
		if (bitmap == null || lut == null)
		{
			return bitmap;
		}

		Bitmap mutable = bitmap.isMutable() ? bitmap.copy(Config.ARGB_8888, true) : bitmap.copy(Config.ARGB_8888, true);
		int width = mutable.getWidth();
		int height = mutable.getHeight();
		int[] pixels = new int[width * height];
		mutable.getPixels(pixels, 0, width, 0, 0, width, height);

		for (int i = 0; i < pixels.length; i++)
		{
			int color = pixels[i];
			float red = Color.red(color) / 255.0f;
			float green = Color.green(color) / 255.0f;
			float blue = Color.blue(color) / 255.0f;

			float[] graded = sample(lut, red, green, blue);
			pixels[i] = Color.argb(Color.alpha(color),
					clampToByte(graded[0]),
					clampToByte(graded[1]),
					clampToByte(graded[2]));
		}

		mutable.setPixels(pixels, 0, width, 0, 0, width, height);
		return mutable;
	}

	private static float[] sample(CubeLutParser.CubeLut lut, float red, float green, float blue)
	{
		float[] result = new float[3];
		float[] domain = remapDomain(lut, red, green, blue);
		float x = domain[0] * (lut.size - 1);
		float y = domain[1] * (lut.size - 1);
		float z = domain[2] * (lut.size - 1);

		int x0 = clampIndex((int) Math.floor(x), lut.size);
		int y0 = clampIndex((int) Math.floor(y), lut.size);
		int z0 = clampIndex((int) Math.floor(z), lut.size);
		int x1 = clampIndex(x0 + 1, lut.size);
		int y1 = clampIndex(y0 + 1, lut.size);
		int z1 = clampIndex(z0 + 1, lut.size);

		float tx = x - x0;
		float ty = y - y0;
		float tz = z - z0;

		float[] c000 = read(lut, x0, y0, z0);
		float[] c100 = read(lut, x1, y0, z0);
		float[] c010 = read(lut, x0, y1, z0);
		float[] c110 = read(lut, x1, y1, z0);
		float[] c001 = read(lut, x0, y0, z1);
		float[] c101 = read(lut, x1, y0, z1);
		float[] c011 = read(lut, x0, y1, z1);
		float[] c111 = read(lut, x1, y1, z1);

		for (int channel = 0; channel < 3; channel++)
		{
			float c00 = lerp(c000[channel], c100[channel], tx);
			float c10 = lerp(c010[channel], c110[channel], tx);
			float c01 = lerp(c001[channel], c101[channel], tx);
			float c11 = lerp(c011[channel], c111[channel], tx);
			float c0 = lerp(c00, c10, ty);
			float c1 = lerp(c01, c11, ty);
			result[channel] = lerp(c0, c1, tz);
		}
		return result;
	}

	private static float[] remapDomain(CubeLutParser.CubeLut lut, float red, float green, float blue)
	{
		float[] result = new float[3];
		float[] source = new float[] { red, green, blue };
		for (int channel = 0; channel < 3; channel++)
		{
			float min = lut.domainMin[channel];
			float max = lut.domainMax[channel];
			float range = max - min;
			if (range < 0.000001f)
			{
				range = 1.0f;
			}
			float normalized = (source[channel] - min) / range;
			result[channel] = normalized < 0.0f ? 0.0f : (normalized > 1.0f ? 1.0f : normalized);
		}
		return result;
	}

	private static float[] read(CubeLutParser.CubeLut lut, int red, int green, int blue)
	{
		int index = ((blue * lut.size * lut.size) + (green * lut.size) + red) * 3;
		return new float[] { lut.values[index], lut.values[index + 1], lut.values[index + 2] };
	}

	private static int clampIndex(int index, int size)
	{
		if (index < 0)
		{
			return 0;
		}
		if (index >= size)
		{
			return size - 1;
		}
		return index;
	}

	private static float lerp(float start, float end, float amount)
	{
		return start + (end - start) * amount;
	}

	private static int clampToByte(float value)
	{
		int result = Math.round(value * 255.0f);
		if (result < 0)
		{
			return 0;
		}
		if (result > 255)
		{
			return 255;
		}
		return result;
	}
}
