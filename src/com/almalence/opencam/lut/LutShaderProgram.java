package com.almalence.opencam.lut;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;

import android.opengl.GLES11Ext;
import android.opengl.GLES20;
import android.opengl.GLES30;

public final class LutShaderProgram
{
	private static final float[] FULL_RECTANGLE_VERTICES = new float[] {
			-1.0f, -1.0f,
			1.0f, -1.0f,
			-1.0f, 1.0f,
			1.0f, 1.0f };

	private static final float[] FULL_RECTANGLE_TEX_COORDS = new float[] {
			0.0f, 1.0f,
			1.0f, 1.0f,
			0.0f, 0.0f,
			1.0f, 0.0f };

	private static final String VERTEX_SHADER =
			"#version 300 es\n" +
			"in vec4 aPosition;\n" +
			"in vec4 aTextureCoord;\n" +
			"uniform mat4 uTexMatrix;\n" +
			"out vec2 vTextureCoord;\n" +
			"void main() {\n" +
			"  gl_Position = aPosition;\n" +
			"  vTextureCoord = (uTexMatrix * aTextureCoord).xy;\n" +
			"}\n";

	private static final String FRAGMENT_SHADER =
			"#version 300 es\n" +
			"#extension GL_OES_EGL_image_external_essl3 : require\n" +
			"precision highp float;\n" +
			"uniform samplerExternalOES uTexture;\n" +
			"uniform sampler3D uLutTexture;\n" +
			"uniform int uApplyLut;\n" +
			"uniform vec3 uDomainMin;\n" +
			"uniform vec3 uDomainMax;\n" +
			"in vec2 vTextureCoord;\n" +
			"out vec4 outColor;\n" +
			"vec3 remapDomain(vec3 color) {\n" +
			"  vec3 domainRange = max(uDomainMax - uDomainMin, vec3(0.000001));\n" +
			"  return clamp((color - uDomainMin) / domainRange, 0.0, 1.0);\n" +
			"}\n" +
			"void main() {\n" +
			"  vec4 source = texture(uTexture, vTextureCoord);\n" +
			"  if (uApplyLut == 1) {\n" +
			"    source.rgb = texture(uLutTexture, remapDomain(source.rgb)).rgb;\n" +
			"  }\n" +
			"  outColor = source;\n" +
			"}\n";

	private final FloatBuffer vertexBuffer = allocate(FULL_RECTANGLE_VERTICES);
	private final FloatBuffer textureBuffer = allocate(FULL_RECTANGLE_TEX_COORDS);

	private int programId;
	private int lutTextureId;
	private int positionHandle;
	private int textureCoordHandle;
	private int textureHandle;
	private int texMatrixHandle;
	private int lutTextureHandle;
	private int applyHandle;
	private int domainMinHandle;
	private int domainMaxHandle;
	private int viewportWidth;
	private int viewportHeight;
	private CubeLutParser.CubeLut currentLut;

	public void init()
	{
		programId = linkProgram(compileShader(GLES30.GL_VERTEX_SHADER, VERTEX_SHADER),
				compileShader(GLES30.GL_FRAGMENT_SHADER, FRAGMENT_SHADER));
		positionHandle = GLES30.glGetAttribLocation(programId, "aPosition");
		textureCoordHandle = GLES30.glGetAttribLocation(programId, "aTextureCoord");
		textureHandle = GLES30.glGetUniformLocation(programId, "uTexture");
		texMatrixHandle = GLES30.glGetUniformLocation(programId, "uTexMatrix");
		lutTextureHandle = GLES30.glGetUniformLocation(programId, "uLutTexture");
		applyHandle = GLES30.glGetUniformLocation(programId, "uApplyLut");
		domainMinHandle = GLES30.glGetUniformLocation(programId, "uDomainMin");
		domainMaxHandle = GLES30.glGetUniformLocation(programId, "uDomainMax");

		int[] textures = new int[1];
		GLES30.glGenTextures(1, textures, 0);
		lutTextureId = textures[0];
		GLES30.glBindTexture(GLES30.GL_TEXTURE_3D, lutTextureId);
		GLES30.glTexParameteri(GLES30.GL_TEXTURE_3D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR);
		GLES30.glTexParameteri(GLES30.GL_TEXTURE_3D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR);
		GLES30.glTexParameteri(GLES30.GL_TEXTURE_3D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE);
		GLES30.glTexParameteri(GLES30.GL_TEXTURE_3D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE);
		GLES30.glTexParameteri(GLES30.GL_TEXTURE_3D, GLES30.GL_TEXTURE_WRAP_R, GLES30.GL_CLAMP_TO_EDGE);
		GLES30.glBindTexture(GLES30.GL_TEXTURE_3D, 0);
	}

	public void setLut(CubeLutParser.CubeLut lut)
	{
		currentLut = lut;
		if (lut == null || lutTextureId == 0)
		{
			return;
		}

		ByteBuffer buffer = ByteBuffer.allocateDirect(lut.values.length * 4).order(ByteOrder.nativeOrder());
		for (float value : lut.values)
		{
			buffer.putFloat(value);
		}
		buffer.position(0);

		GLES30.glBindTexture(GLES30.GL_TEXTURE_3D, lutTextureId);
		GLES30.glPixelStorei(GLES30.GL_UNPACK_ALIGNMENT, 1);
		GLES30.glTexImage3D(GLES30.GL_TEXTURE_3D, 0, GLES30.GL_RGB16F, lut.size, lut.size, lut.size, 0,
				GLES30.GL_RGB, GLES30.GL_FLOAT, buffer);
		GLES30.glBindTexture(GLES30.GL_TEXTURE_3D, 0);
	}

	public void draw(int externalTextureId, float[] texMatrix, boolean applyLut)
	{
		if (viewportWidth > 0 && viewportHeight > 0)
		{
			GLES30.glViewport(0, 0, viewportWidth, viewportHeight);
		}

		GLES30.glUseProgram(programId);

		vertexBuffer.position(0);
		GLES30.glVertexAttribPointer(positionHandle, 2, GLES20.GL_FLOAT, false, 0, vertexBuffer);
		GLES30.glEnableVertexAttribArray(positionHandle);

		textureBuffer.position(0);
		GLES30.glVertexAttribPointer(textureCoordHandle, 2, GLES20.GL_FLOAT, false, 0, textureBuffer);
		GLES30.glEnableVertexAttribArray(textureCoordHandle);

		GLES30.glUniformMatrix4fv(texMatrixHandle, 1, false, texMatrix, 0);
		GLES30.glUniform1i(textureHandle, 0);
		GLES30.glUniform1i(lutTextureHandle, 1);
		GLES30.glUniform1i(applyHandle, applyLut && currentLut != null ? 1 : 0);

		if (currentLut != null)
		{
			GLES30.glUniform3f(domainMinHandle, currentLut.domainMin[0], currentLut.domainMin[1], currentLut.domainMin[2]);
			GLES30.glUniform3f(domainMaxHandle, currentLut.domainMax[0], currentLut.domainMax[1], currentLut.domainMax[2]);
		}
		else
		{
			GLES30.glUniform3f(domainMinHandle, 0.0f, 0.0f, 0.0f);
			GLES30.glUniform3f(domainMaxHandle, 1.0f, 1.0f, 1.0f);
		}

		GLES30.glActiveTexture(GLES30.GL_TEXTURE0);
		GLES30.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, externalTextureId);
		GLES30.glActiveTexture(GLES30.GL_TEXTURE1);
		GLES30.glBindTexture(GLES30.GL_TEXTURE_3D, lutTextureId);
		GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4);

		GLES30.glDisableVertexAttribArray(positionHandle);
		GLES30.glDisableVertexAttribArray(textureCoordHandle);
		GLES30.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, 0);
		GLES30.glBindTexture(GLES30.GL_TEXTURE_3D, 0);
		GLES30.glUseProgram(0);
	}

	public void setViewport(int width, int height)
	{
		viewportWidth = width;
		viewportHeight = height;
	}

	public void release()
	{
		if (programId != 0)
		{
			GLES30.glDeleteProgram(programId);
			programId = 0;
		}
		if (lutTextureId != 0)
		{
			int[] textures = new int[] { lutTextureId };
			GLES30.glDeleteTextures(1, textures, 0);
			lutTextureId = 0;
		}
		currentLut = null;
	}

	private static FloatBuffer allocate(float[] values)
	{
		FloatBuffer buffer = ByteBuffer.allocateDirect(values.length * 4).order(ByteOrder.nativeOrder()).asFloatBuffer();
		buffer.put(values);
		buffer.position(0);
		return buffer;
	}

	private static int compileShader(int type, String source)
	{
		int shader = GLES30.glCreateShader(type);
		GLES30.glShaderSource(shader, source);
		GLES30.glCompileShader(shader);
		int[] result = new int[1];
		GLES30.glGetShaderiv(shader, GLES30.GL_COMPILE_STATUS, result, 0);
		if (result[0] == 0)
		{
			String message = GLES30.glGetShaderInfoLog(shader);
			GLES30.glDeleteShader(shader);
			throw new RuntimeException("LUT shader compile failed: " + message);
		}
		return shader;
	}

	private static int linkProgram(int vertexShader, int fragmentShader)
	{
		int program = GLES30.glCreateProgram();
		GLES30.glAttachShader(program, vertexShader);
		GLES30.glAttachShader(program, fragmentShader);
		GLES30.glLinkProgram(program);
		int[] result = new int[1];
		GLES30.glGetProgramiv(program, GLES30.GL_LINK_STATUS, result, 0);
		GLES30.glDeleteShader(vertexShader);
		GLES30.glDeleteShader(fragmentShader);
		if (result[0] == 0)
		{
			String message = GLES30.glGetProgramInfoLog(program);
			GLES30.glDeleteProgram(program);
			throw new RuntimeException("LUT program link failed: " + message);
		}
		return program;
	}
}
