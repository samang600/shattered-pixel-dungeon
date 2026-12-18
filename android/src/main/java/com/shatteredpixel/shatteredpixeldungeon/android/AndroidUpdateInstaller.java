/*
 * Pixel Dungeon
 * Copyright (C) 2012-2015 Oleg Dolya
 *
 * Shattered Pixel Dungeon
 * Copyright (C) 2014-2026 Evan Debenham
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <http://www.gnu.org/licenses/>
 */

package com.shatteredpixel.shatteredpixeldungeon.android;

import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInstaller;
import android.os.Build;

import com.watabou.utils.PlatformSupport;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;

//Downloads an update .apk into the app's cache and hands it to the system package installer.
//The system then asks the player to confirm the install (and, the first time, to allow this
//app to install updates).
public class AndroidUpdateInstaller {

	private static final String APK_NAME = "update.apk";

	private static volatile boolean running = false;
	private static volatile PlatformSupport.UpdateInstallListener activeListener;

	public static void start( final Context context, final String url, final PlatformSupport.UpdateInstallListener listener ){
		if (running){
			listener.onFailed("already updating");
			return;
		}
		running = true;
		activeListener = listener;

		final Context app = context.getApplicationContext();
		Thread thread = new Thread("update-download"){
			@Override
			public void run() {
				try {
					File apk = download(app, url, listener);
					install(app, apk);
					listener.onInstallStarted();
				} catch (Throwable t){
					activeListener = null;
					listener.onFailed(describe(t));
				} finally {
					running = false;
				}
			}
		};
		thread.setDaemon(true);
		thread.start();
	}

	private static String describe( Throwable t ){
		String msg = t.getMessage();
		return t.getClass().getSimpleName() + (msg == null ? "" : ": " + msg);
	}

	private static File download( Context context, String url, PlatformSupport.UpdateInstallListener listener ) throws Exception {
		File apk = new File(context.getCacheDir(), APK_NAME);
		if (apk.exists()) apk.delete();

		HttpURLConnection connection = null;
		//github release downloads redirect to another host, follow a few of those by hand
		//so that it also works if a redirect changes protocol or the default handling is off
		for (int redirects = 0; redirects < 6; redirects++){
			connection = (HttpURLConnection) new URL(url).openConnection();
			connection.setConnectTimeout(15000);
			connection.setReadTimeout(30000);
			connection.setInstanceFollowRedirects(false);
			connection.setRequestProperty("Accept", "application/octet-stream");
			int code = connection.getResponseCode();
			if (code >= 300 && code < 400){
				String location = connection.getHeaderField("Location");
				connection.disconnect();
				if (location == null) throw new Exception("redirect without location");
				url = new URL(new URL(url), location).toString();
				connection = null;
			} else if (code != 200){
				connection.disconnect();
				throw new Exception("HTTP " + code);
			} else {
				break;
			}
		}
		if (connection == null) throw new Exception("too many redirects");

		try {
			long total = connection.getContentLength();
			long done = 0;
			int lastPercent = -1;
			InputStream in = connection.getInputStream();
			OutputStream out = new FileOutputStream(apk);
			try {
				byte[] buffer = new byte[64 * 1024];
				int read;
				while ((read = in.read(buffer)) != -1){
					out.write(buffer, 0, read);
					done += read;
					if (total > 0){
						int percent = (int)(done * 100 / total);
						if (percent != lastPercent){
							lastPercent = percent;
							listener.onProgress(percent / 100f);
						}
					}
				}
			} finally {
				out.close();
				in.close();
			}
			if (done == 0 || (total > 0 && done != total)){
				throw new Exception("incomplete download");
			}
		} finally {
			connection.disconnect();
		}
		return apk;
	}

	private static void install( Context context, File apk ) throws Exception {
		PackageInstaller installer = context.getPackageManager().getPackageInstaller();

		PackageInstaller.SessionParams params =
				new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
		params.setAppPackageName(context.getPackageName());
		params.setSize(apk.length());
		if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S){
			//lets later updates install without a confirmation when the system allows it
			params.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED);
		}

		int sessionId = installer.createSession(params);
		PackageInstaller.Session session = installer.openSession(sessionId);
		try {
			InputStream in = new FileInputStream(apk);
			OutputStream out = session.openWrite("update", 0, apk.length());
			try {
				byte[] buffer = new byte[64 * 1024];
				int read;
				while ((read = in.read(buffer)) != -1){
					out.write(buffer, 0, read);
				}
				session.fsync(out);
			} finally {
				out.close();
				in.close();
			}

			Intent intent = new Intent(context, Receiver.class);
			int flags = PendingIntent.FLAG_UPDATE_CURRENT;
			//the system needs to add the install status to the intent
			if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) flags |= PendingIntent.FLAG_MUTABLE;
			PendingIntent pending = PendingIntent.getBroadcast(context, sessionId, intent, flags);
			session.commit(pending.getIntentSender());
		} catch (Exception e){
			session.abandon();
			throw e;
		} finally {
			session.close();
		}
	}

	//receives the result of the install from the system
	public static class Receiver extends BroadcastReceiver {
		@Override
		public void onReceive(Context context, Intent intent) {
			int status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE);
			if (status == PackageInstaller.STATUS_PENDING_USER_ACTION){
				//the system wants the player to confirm, show its confirmation screen
				Intent confirm = intent.getParcelableExtra(Intent.EXTRA_INTENT);
				if (confirm != null){
					confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
					try {
						context.startActivity(confirm);
					} catch (Exception e){
						fail(describe(e));
					}
				} else {
					fail("no confirmation screen");
				}
			} else if (status != PackageInstaller.STATUS_SUCCESS){
				String message = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE);
				fail(message == null ? "status " + status : message);
			}
			//on success the system restarts the app with the new version, nothing to do
		}

		private void fail( String reason ){
			PlatformSupport.UpdateInstallListener listener = activeListener;
			activeListener = null;
			if (listener != null) listener.onFailed(reason);
		}
	}
}
