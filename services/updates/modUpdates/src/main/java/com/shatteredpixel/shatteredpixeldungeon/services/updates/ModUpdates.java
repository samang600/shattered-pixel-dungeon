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

package com.shatteredpixel.shatteredpixeldungeon.services.updates;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Net;
import com.watabou.noosa.Game;
import com.watabou.utils.Bundle;

import javax.net.ssl.SSLProtocolException;

//Update checker for this modded build. Updates are published as GitHub releases of the mod's
//own repository, tagged "mod-<build number>", each with an installable .apk attached.
public class ModUpdates extends UpdateService {

	public static final String REPO = "samang600/shattered-pixel-dungeon";
	public static final String TAG_PREFIX = "mod-";

	@Override
	public boolean supportsUpdatePrompts() {
		return true;
	}

	@Override
	public boolean supportsBetaChannel() {
		return false;
	}

	//the build number a release tag stands for, or -1 if it isn't one of this mod's releases
	public static int buildNumber( String tag ){
		if (tag == null || !tag.startsWith(TAG_PREFIX)) return -1;
		try {
			return Integer.parseInt(tag.substring(TAG_PREFIX.length()).trim());
		} catch (NumberFormatException e){
			return -1;
		}
	}

	//picks the newest release that is newer than the given build, or null if there is none
	public static AvailableUpdateData newestUpdate( Bundle[] releases, int currentBuild ){
		AvailableUpdateData best = null;
		int bestBuild = currentBuild;

		for (Bundle release : releases){
			if (release.contains("draft") && release.getBoolean("draft")) continue;

			int build = buildNumber(release.getString("tag_name"));
			if (build <= bestBuild) continue;

			String apk = null;
			if (release.contains("assets")){
				for (Bundle asset : release.getBundleArray("assets")){
					String name = asset.getString("name");
					if (name != null && name.toLowerCase().endsWith(".apk")){
						apk = asset.getString("browser_download_url");
						break;
					}
				}
			}
			//a release with nothing to install isn't an update we can offer
			if (apk == null) continue;

			AvailableUpdateData update = new AvailableUpdateData();
			update.versionName = release.getString("name");
			if (update.versionName == null || update.versionName.isEmpty()){
				update.versionName = release.getString("tag_name");
			}
			update.versionCode = build;
			String body = release.contains("body") ? release.getString("body") : null;
			update.desc = (body == null || body.trim().isEmpty() || body.trim().equals("null")) ? null : body.trim();
			update.URL = release.getString("html_url");
			update.packageURL = apk;

			best = update;
			bestBuild = build;
		}
		return best;
	}

	@Override
	public void checkForUpdate(boolean useMetered, boolean includeBetas, final UpdateResultCallback callback) {

		if (!useMetered && !Game.platform.connectedToUnmeteredNetwork()){
			callback.onConnectionFailed();
			return;
		}

		Net.HttpRequest httpGet = new Net.HttpRequest(Net.HttpMethods.GET);
		httpGet.setUrl("https://api.github.com/repos/" + REPO + "/releases?per_page=30");
		httpGet.setHeader("Accept", "application/vnd.github.v3+json");

		Gdx.net.sendHttpRequest(httpGet, new Net.HttpResponseListener() {
			@Override
			public void handleHttpResponse(Net.HttpResponse httpResponse) {
				try {
					if (httpResponse.getStatus().getStatusCode() != 200){
						callback.onConnectionFailed();
						return;
					}
					Bundle[] releases = Bundle.read( httpResponse.getResultAsStream() ).getBundleArray();
					AvailableUpdateData update = newestUpdate(releases, Game.modBuild);
					if (update == null){
						callback.onNoUpdateFound();
					} else {
						callback.onUpdateAvailable(update);
					}
				} catch (Exception e) {
					Game.reportException( e );
					callback.onConnectionFailed();
				}
			}

			@Override
			public void failed(Throwable t) {
				if (t instanceof SSLProtocolException){
					callback.onNoUpdateFound();
				} else {
					Game.reportException(t);
					callback.onConnectionFailed();
				}
			}

			@Override
			public void cancelled() {
				callback.onConnectionFailed();
			}
		});

	}

	@Override
	public void initializeUpdate(AvailableUpdateData update) {
		//fallback when the update can't be installed in-app: open the download in a browser
		Game.platform.openURI( update.packageURL != null ? update.packageURL : update.URL );
	}

	@Override
	public boolean supportsReviews() {
		return false;
	}

	@Override
	public void initializeReview(ReviewResultCallback callback) {
		callback.onComplete();
	}

	@Override
	public void openReviewURI() {
		//does nothing
	}
}
