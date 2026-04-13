package com.almalence.opencam.lut;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.Charset;
import java.util.Locale;

public final class CubeLutParser
{
	public static final int[] SUPPORTED_SIZES = new int[] { 17, 33, 65 };

	public static final class CubeLut
	{
		public final int size;
		public final float[] values;
		public final float[] domainMin = new float[] { 0.0f, 0.0f, 0.0f };
		public final float[] domainMax = new float[] { 1.0f, 1.0f, 1.0f };
		public String title = "";

		CubeLut(int size)
		{
			this.size = size;
			this.values = new float[size * size * size * 3];
		}
	}

	private CubeLutParser()
	{
	}

	public static CubeLut parseCube(InputStream inputStream) throws IOException
	{
		BufferedReader reader = new BufferedReader(new InputStreamReader(inputStream, Charset.forName("UTF-8")));
		String line;
		String pendingTitle = "";
		float[] pendingDomainMin = new float[] { 0.0f, 0.0f, 0.0f };
		float[] pendingDomainMax = new float[] { 1.0f, 1.0f, 1.0f };
		CubeLut cubeLut = null;
		int entryIndex = 0;

		try
		{
			while ((line = reader.readLine()) != null)
			{
				line = stripBom(line);
				line = stripInlineComment(line).trim();
				if (line.length() == 0)
				{
					continue;
				}

				String[] parts = line.split("\\s+");
				String keyword = parts[0].toUpperCase(Locale.US);
				if ("TITLE".equals(keyword))
				{
					pendingTitle = extractTitle(line);
					if (cubeLut != null)
					{
						cubeLut.title = pendingTitle;
					}
					continue;
				}
				if ("DOMAIN_MIN".equals(keyword))
				{
					if (cubeLut != null)
					{
						parseVector(parts, cubeLut.domainMin, keyword);
					}
					else
					{
						parseVector(parts, pendingDomainMin, keyword);
					}
					continue;
				}
				if ("DOMAIN_MAX".equals(keyword))
				{
					if (cubeLut != null)
					{
						parseVector(parts, cubeLut.domainMax, keyword);
					}
					else
					{
						parseVector(parts, pendingDomainMax, keyword);
					}
					continue;
				}
				if ("LUT_1D_SIZE".equals(keyword))
				{
					throw new IOException("Only LUT_3D_SIZE .cube files are supported.");
				}
				if ("LUT_3D_SIZE".equals(keyword))
				{
					if (parts.length < 2)
					{
						throw new IOException("Missing LUT_3D_SIZE value.");
					}
					int size = parseInteger(parts[1], "LUT_3D_SIZE");
					if (!isSupportedSize(size))
					{
						throw new IOException("Unsupported LUT size " + size + ". Supported sizes: 17, 33, 65.");
					}
					cubeLut = new CubeLut(size);
					cubeLut.title = pendingTitle;
					copyVector(pendingDomainMin, cubeLut.domainMin);
					copyVector(pendingDomainMax, cubeLut.domainMax);
					continue;
				}

				if (cubeLut == null)
				{
					throw new IOException("Encountered LUT data before LUT_3D_SIZE.");
				}
				if (parts.length != 3)
				{
					throw new IOException("Malformed LUT row: " + line);
				}

				if (entryIndex >= cubeLut.values.length / 3)
				{
					throw new IOException("LUT contains more rows than expected for size " + cubeLut.size + ".");
				}

				int offset = entryIndex * 3;
				cubeLut.values[offset] = parseFloat(parts[0], "red");
				cubeLut.values[offset + 1] = parseFloat(parts[1], "green");
				cubeLut.values[offset + 2] = parseFloat(parts[2], "blue");
				entryIndex++;
			}
		}
		finally
		{
			reader.close();
		}

		if (cubeLut == null)
		{
			throw new IOException("LUT_3D_SIZE was not found in the .cube file.");
		}

		int expectedRows = cubeLut.size * cubeLut.size * cubeLut.size;
		if (entryIndex != expectedRows)
		{
			throw new IOException("LUT entry count mismatch. Expected " + expectedRows + " rows but found "
					+ entryIndex + ".");
		}

		if (cubeLut.title == null || cubeLut.title.trim().length() == 0)
		{
			cubeLut.title = String.format(Locale.US, "LUT %dx%dx%d", cubeLut.size, cubeLut.size, cubeLut.size);
		}
		return cubeLut;
	}

	public static CubeLut createIdentityLut(int size, String title)
	{
		if (!isSupportedSize(size))
		{
			size = 17;
		}
		CubeLut cubeLut = new CubeLut(size);
		cubeLut.title = title;
		int offset = 0;
		for (int blue = 0; blue < size; blue++)
		{
			float b = normalizeIndex(blue, size);
			for (int green = 0; green < size; green++)
			{
				float g = normalizeIndex(green, size);
				for (int red = 0; red < size; red++)
				{
					float r = normalizeIndex(red, size);
					cubeLut.values[offset++] = r;
					cubeLut.values[offset++] = g;
					cubeLut.values[offset++] = b;
				}
			}
		}
		return cubeLut;
	}

	private static String stripBom(String line)
	{
		if (line != null && line.length() > 0 && line.charAt(0) == '\ufeff')
		{
			return line.substring(1);
		}
		return line;
	}

	private static void parseVector(String[] parts, float[] out, String keyword) throws IOException
	{
		if (parts.length < 4)
		{
			throw new IOException("Malformed " + keyword + " line.");
		}
		out[0] = parseFloat(parts[1], keyword + " x");
		out[1] = parseFloat(parts[2], keyword + " y");
		out[2] = parseFloat(parts[3], keyword + " z");
	}

	private static void copyVector(float[] source, float[] target)
	{
		target[0] = source[0];
		target[1] = source[1];
		target[2] = source[2];
	}

	private static String stripInlineComment(String line)
	{
		int commentIndex = line.indexOf('#');
		return commentIndex >= 0 ? line.substring(0, commentIndex) : line;
	}

	private static String extractTitle(String line)
	{
		String title = line.substring("TITLE".length()).trim();
		if (title.startsWith("\"") && title.endsWith("\"") && title.length() > 1)
		{
			title = title.substring(1, title.length() - 1);
		}
		return title;
	}

	private static float normalizeIndex(int index, int size)
	{
		return size <= 1 ? 0.0f : (float) index / (float) (size - 1);
	}

	private static boolean isSupportedSize(int size)
	{
		for (int supported : SUPPORTED_SIZES)
		{
			if (supported == size)
			{
				return true;
			}
		}
		return false;
	}

	private static int parseInteger(String value, String label) throws IOException
	{
		try
		{
			return Integer.parseInt(value);
		}
		catch (NumberFormatException e)
		{
			throw new IOException("Invalid " + label + " value: " + value, e);
		}
	}

	private static float parseFloat(String value, String label) throws IOException
	{
		try
		{
			return Float.parseFloat(value);
		}
		catch (NumberFormatException e)
		{
			throw new IOException("Invalid " + label + " value: " + value, e);
		}
	}
}
