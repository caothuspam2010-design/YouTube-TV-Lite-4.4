package com.youtubetv.lite44.network;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.youtubetv.lite44.model.ChannelPageResult;
import com.youtubetv.lite44.model.CommentItem;
import com.youtubetv.lite44.model.NextVideoResult;
import com.youtubetv.lite44.model.VideoChapter;
import com.youtubetv.lite44.model.VideoItem;
import com.youtubetv.lite44.player.ChapterController;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Pure JVM-testable JSON parsers for YouTube InnerTube {@code /next}, {@code /browse} (Channel pages
 * + continuation pagination), and YouTube Search Autocomplete API responses.
 */
public final class InnerTubeContentParser {

    private InnerTubeContentParser() {
    }

    public static NextVideoResult parseNextResponse(String jsonStr) {
        List<VideoItem> related = new ArrayList<>();
        List<VideoChapter> chapters = new ArrayList<>();
        List<CommentItem> comments = new ArrayList<>();
        String channelId = "";
        String channelTitle = "";
        String channelAvatar = "";
        String subscriberCount = "";
        String likeCount = "";
        String description = "";

        if (jsonStr == null || jsonStr.trim().isEmpty()) {
            return new NextVideoResult(related, chapters, comments, channelId, channelTitle, channelAvatar,
                    subscriberCount, likeCount, description);
        }

        try {
            JsonElement parsed = new JsonParser().parse(jsonStr);
            if (parsed == null || !parsed.isJsonObject()) {
                return new NextVideoResult(related, chapters, comments, channelId, channelTitle, channelAvatar,
                        subscriberCount, likeCount, description);
            }
            JsonObject root = parsed.getAsJsonObject();

            // 1. Primary video info (description, channelId, subscriber count, like count, preview comments)
            JsonObject twoCol = getObj(getObj(root, "contents"), "twoColumnWatchNextResults");
            if (twoCol != null) {
                JsonArray primaryList = getArr(getObj(getObj(twoCol, "results"), "results"), "contents");
                if (primaryList != null) {
                    for (JsonElement el : primaryList) {
                        if (!el.isJsonObject()) continue;
                        JsonObject item = el.getAsJsonObject();
                        if (item.has("videoPrimaryInfoRenderer")) {
                            JsonObject prim = getObj(item, "videoPrimaryInfoRenderer");
                            likeCount = extractLikeCountFromPrimaryInfo(prim);
                        } else if (item.has("videoSecondaryInfoRenderer")) {
                            JsonObject sec = getObj(item, "videoSecondaryInfoRenderer");
                            JsonObject owner = getObj(getObj(sec, "owner"), "videoOwnerRenderer");
                            if (owner != null) {
                                channelTitle = extractText(getObj(owner, "title"));
                                subscriberCount = extractText(getObj(owner, "subscriberCountText"));
                                channelAvatar = extractLastThumbnailUrl(getObj(owner, "thumbnail"));
                                channelId = extractBrowseId(getObj(owner, "navigationEndpoint"));
                                if (channelId.isEmpty()) {
                                    channelId = extractBrowseIdFromRuns(getObj(owner, "title"));
                                }
                            }
                            if (sec != null) {
                                String desc = extractText(getObj(sec, "attributedDescription"));
                                if (desc.isEmpty()) {
                                    desc = extractText(getObj(sec, "description"));
                                }
                                if (!desc.isEmpty()) {
                                    description = desc;
                                }
                            }
                        } else if (item.has("itemSectionRenderer")) {
                            extractCommentsFromItemSection(getObj(item, "itemSectionRenderer"), comments);
                        }
                    }
                }

                // 2. Secondary results (YouTube algorithm related videos)
                Set<String> seenIds = new HashSet<>();
                JsonArray secResults = getArr(getObj(getObj(twoCol, "secondaryResults"), "secondaryResults"), "results");
                if (secResults != null) {
                    for (JsonElement el : secResults) {
                        if (!el.isJsonObject()) continue;
                        JsonObject rObj = el.getAsJsonObject();
                        VideoItem vid = null;
                        if (rObj.has("compactVideoRenderer")) {
                            vid = parseVideoRendererObject(getObj(rObj, "compactVideoRenderer"));
                        } else if (rObj.has("lockupViewModel")) {
                            vid = parseLockupViewModel(getObj(rObj, "lockupViewModel"));
                        } else if (rObj.has("itemSectionRenderer")) {
                            JsonArray subArr = getArr(getObj(rObj, "itemSectionRenderer"), "contents");
                            if (subArr != null) {
                                for (JsonElement subEl : subArr) {
                                    if (!subEl.isJsonObject()) continue;
                                    JsonObject subObj = subEl.getAsJsonObject();
                                    VideoItem subVid = null;
                                    if (subObj.has("compactVideoRenderer")) {
                                        subVid = parseVideoRendererObject(getObj(subObj, "compactVideoRenderer"));
                                    } else if (subObj.has("lockupViewModel")) {
                                        subVid = parseLockupViewModel(getObj(subObj, "lockupViewModel"));
                                    }
                                    if (subVid != null && !subVid.getVideoId().isEmpty() && seenIds.add(subVid.getVideoId())) {
                                        related.add(subVid);
                                    }
                                }
                            }
                        }
                        if (vid != null && !vid.getVideoId().isEmpty() && seenIds.add(vid.getVideoId())) {
                            related.add(vid);
                        }
                    }
                }
            }

            // 3. Chapters from engagementPanels (macroMarkersListRenderer)
            JsonArray panels = getArr(root, "engagementPanels");
            if (panels != null) {
                extractChaptersFromPanels(panels, chapters);
            }
            // Fallback: parse timestamps directly from description if engagementPanels lacked macroMarkers
            if (chapters.isEmpty() && !description.isEmpty()) {
                chapters.addAll(ChapterController.parseChaptersFromDescription(description));
            }

            // 4. Comments preview from engagementPanels or frameworkUpdates if present
            if (comments.isEmpty() && panels != null) {
                extractCommentsFromPanels(panels, comments);
            }
        } catch (Throwable ignored) {
        }

        return new NextVideoResult(related, chapters, comments, channelId, channelTitle, channelAvatar,
                subscriberCount, likeCount, description);
    }

    public static ChannelPageResult parseChannelBrowseResponse(String jsonStr, String fallbackChannelId) {
        String channelId = fallbackChannelId != null ? fallbackChannelId : "";
        String title = "";
        String subscriberCount = "";
        String description = "";
        String avatarUrl = "";
        String bannerUrl = "";
        String continuation = "";
        String videosParams = "";
        String shortsParams = "";
        String liveParams = "";
        List<VideoItem> videos = new ArrayList<>();
        Set<String> seenIds = new HashSet<>();

        if (jsonStr == null || jsonStr.trim().isEmpty()) {
            return new ChannelPageResult(channelId, title, subscriberCount, description, avatarUrl, bannerUrl,
                    videos, continuation, videosParams, shortsParams, liveParams);
        }

        try {
            JsonElement parsed = new JsonParser().parse(jsonStr);
            if (parsed == null || !parsed.isJsonObject()) {
                return new ChannelPageResult(channelId, title, subscriberCount, description, avatarUrl, bannerUrl,
                        videos, continuation, videosParams, shortsParams, liveParams);
            }
            JsonObject root = parsed.getAsJsonObject();

            // Channel header (c4TabbedHeaderRenderer or pageHeaderRenderer)
            JsonObject header = getObj(root, "header");
            if (header != null) {
                JsonObject c4 = getObj(header, "c4TabbedHeaderRenderer");
                if (c4 != null) {
                    title = optStr(c4, "title");
                    if (c4.has("channelId")) channelId = optStr(c4, "channelId");
                    subscriberCount = extractText(getObj(c4, "subscriberCountText"));
                    avatarUrl = extractLastThumbnailUrl(getObj(c4, "avatar"));
                    bannerUrl = extractLastThumbnailUrl(getObj(c4, "banner"));
                }
                JsonObject pageHdr = getObj(getObj(header, "pageHeaderRenderer"), "content");
                JsonObject phvm = getObj(pageHdr, "pageHeaderViewModel");
                if (phvm != null) {
                    if (title.isEmpty()) {
                        title = optStr(getObj(getObj(phvm, "title"), "dynamicTextViewModel"), "text");
                        if (title.isEmpty()) {
                            title = extractText(getObj(getObj(getObj(phvm, "title"), "dynamicTextViewModel"), "text"));
                        }
                    }
                    if (description.isEmpty()) {
                        description = extractText(getObj(getObj(phvm, "description"), "descriptionPreviewViewModel"));
                    }
                    JsonArray metaRows = getArr(getObj(getObj(phvm, "metadata"), "contentMetadataViewModel"), "metadataRows");
                    if (metaRows != null && subscriberCount.isEmpty()) {
                        for (JsonElement rowEl : metaRows) {
                            JsonArray parts = getArr(rowEl.isJsonObject() ? rowEl.getAsJsonObject() : null, "metadataParts");
                            if (parts == null) continue;
                            for (JsonElement pEl : parts) {
                                String t = extractText(getObj(pEl.isJsonObject() ? pEl.getAsJsonObject() : null, "text"));
                                if (t.toLowerCase().contains("người đăng ký") || t.toLowerCase().contains("subscriber")) {
                                    subscriberCount = t;
                                    break;
                                }
                            }
                        }
                    }
                    if (avatarUrl.isEmpty()) {
                        JsonObject avatarVm = getObj(getObj(getObj(phvm, "image"), "decoratedAvatarViewModel"), "avatar");
                        avatarUrl = extractSourcesLastUrl(getObj(getObj(avatarVm, "avatarViewModel"), "image"));
                    }
                }
            }

            JsonObject meta = getObj(getObj(root, "metadata"), "channelMetadataRenderer");
            if (meta != null) {
                if (title.isEmpty()) title = optStr(meta, "title");
                if (description.isEmpty()) description = optStr(meta, "description");
                if (channelId.isEmpty()) channelId = optStr(meta, "externalId");
                if (avatarUrl.isEmpty()) avatarUrl = extractLastThumbnailUrl(getObj(meta, "avatar"));
            }

            // Tabs (Videos / Shorts / Live)
            JsonArray tabs = getArr(getObj(getObj(root, "contents"), "twoColumnBrowseResultsRenderer"), "tabs");
            if (tabs != null) {
                for (JsonElement tabEl : tabs) {
                    if (!tabEl.isJsonObject()) continue;
                    JsonObject tab = getObj(tabEl.getAsJsonObject(), "tabRenderer");
                    if (tab == null) continue;
                    String tabTitle = optStr(tab, "title").toLowerCase();
                    String browseParams = optStr(getObj(getObj(tab, "endpoint"), "browseEndpoint"), "params");
                    if (tabTitle.contains("video")) {
                        videosParams = browseParams;
                    } else if (tabTitle.contains("short")) {
                        shortsParams = browseParams;
                    } else if (tabTitle.contains("trực tiếp") || tabTitle.contains("live")) {
                        liveParams = browseParams;
                    }
                    if (tab.has("content")) {
                        String foundCont = collectVideosAndContinuation(
                                getObj(tab, "content"), videos, seenIds, channelId, title, avatarUrl);
                        if (continuation.isEmpty() && !foundCont.isEmpty()) {
                            continuation = foundCont;
                        }
                    }
                }
            }

            // Continuation pagination response (onResponseReceivedActions -> appendContinuationItemsAction)
            JsonArray actions = getArr(root, "onResponseReceivedActions");
            if (actions != null) {
                for (JsonElement actEl : actions) {
                    if (!actEl.isJsonObject()) continue;
                    JsonObject append = getObj(actEl.getAsJsonObject(), "appendContinuationItemsAction");
                    if (append == null) continue;
                    JsonArray contItems = getArr(append, "continuationItems");
                    String foundCont = collectFromItemArray(contItems, videos, seenIds, channelId, title, avatarUrl);
                    if (!foundCont.isEmpty()) {
                        continuation = foundCont;
                    }
                }
            }
        } catch (Throwable ignored) {
        }

        return new ChannelPageResult(channelId, title, subscriberCount, description, avatarUrl, bannerUrl,
                videos, continuation, videosParams, shortsParams, liveParams);
    }

    /**
     * Parses YouTube Autocomplete JSON/JSONP response:
     * {@code window.google.ac.h(["query",[["suggestion 1",0],["suggestion 2",0]],...])} or raw JSON array.
     */
    public static List<String> parseAutocompleteResponse(String body) {
        List<String> suggestions = new ArrayList<>();
        if (body == null || body.trim().isEmpty()) {
            return suggestions;
        }
        try {
            String clean = body.trim();
            int firstBracket = clean.indexOf('[');
            int lastBracket = clean.lastIndexOf(']');
            if (firstBracket < 0 || lastBracket <= firstBracket) {
                return suggestions;
            }
            clean = clean.substring(firstBracket, lastBracket + 1);
            JsonElement parsed = new JsonParser().parse(clean);
            if (parsed == null || !parsed.isJsonArray()) {
                return suggestions;
            }
            JsonArray root = parsed.getAsJsonArray();
            if (root.size() < 2 || !root.get(1).isJsonArray()) {
                return suggestions;
            }
            JsonArray list = root.get(1).getAsJsonArray();
            Set<String> seen = new HashSet<>();
            for (int i = 0; i < list.size() && suggestions.size() < 10; i++) {
                JsonElement entry = list.get(i);
                String text = "";
                if (entry.isJsonArray() && entry.getAsJsonArray().size() > 0) {
                    JsonElement first = entry.getAsJsonArray().get(0);
                    if (first.isJsonPrimitive()) {
                        text = first.getAsString().trim();
                    }
                } else if (entry.isJsonPrimitive()) {
                    text = entry.getAsString().trim();
                }
                if (!text.isEmpty() && seen.add(text.toLowerCase())) {
                    suggestions.add(text);
                }
            }
        } catch (Throwable ignored) {
        }
        return suggestions;
    }

    private static String collectVideosAndContinuation(
            JsonObject content, List<VideoItem> out, Set<String> seenIds,
            String defaultChannelId, String defaultChannelTitle, String defaultAvatar) {
        if (content == null) return "";
        String continuation = "";

        JsonObject richGrid = getObj(content, "richGridRenderer");
        if (richGrid != null) {
            continuation = collectFromItemArray(getArr(richGrid, "contents"), out, seenIds,
                    defaultChannelId, defaultChannelTitle, defaultAvatar);
        }

        JsonObject secList = getObj(content, "sectionListRenderer");
        if (secList != null) {
            JsonArray secContents = getArr(secList, "contents");
            if (secContents != null) {
                for (JsonElement el : secContents) {
                    if (!el.isJsonObject()) continue;
                    JsonObject itemSec = getObj(el.getAsJsonObject(), "itemSectionRenderer");
                    if (itemSec == null) continue;
                    JsonArray items = getArr(itemSec, "contents");
                    if (items == null) continue;
                    for (JsonElement subEl : items) {
                        if (!subEl.isJsonObject()) continue;
                        JsonObject sub = subEl.getAsJsonObject();
                        if (sub.has("gridRenderer")) {
                            String c = collectFromItemArray(getArr(getObj(sub, "gridRenderer"), "items"),
                                    out, seenIds, defaultChannelId, defaultChannelTitle, defaultAvatar);
                            if (continuation.isEmpty()) continuation = c;
                        } else if (sub.has("shelfRenderer")) {
                            JsonObject shelfContent = getObj(getObj(sub, "shelfRenderer"), "content");
                            JsonArray shelfItems = getArr(getObj(shelfContent, "horizontalListRenderer"), "items");
                            if (shelfItems == null) {
                                shelfItems = getArr(getObj(shelfContent, "expandedShelfContentsRenderer"), "items");
                            }
                            collectFromItemArray(shelfItems, out, seenIds, defaultChannelId, defaultChannelTitle, defaultAvatar);
                        }
                    }
                }
            }
        }
        return continuation;
    }

    private static String collectFromItemArray(
            JsonArray arr, List<VideoItem> out, Set<String> seenIds,
            String defaultChannelId, String defaultChannelTitle, String defaultAvatar) {
        if (arr == null) return "";
        String continuation = "";
        for (JsonElement el : arr) {
            if (!el.isJsonObject()) continue;
            JsonObject obj = el.getAsJsonObject();
            if (obj.has("continuationItemRenderer")) {
                String tok = optStr(getObj(getObj(getObj(obj, "continuationItemRenderer"),
                        "continuationEndpoint"), "continuationCommand"), "token");
                if (!tok.isEmpty()) continuation = tok;
                continue;
            }
            JsonObject target = obj;
            if (obj.has("richItemRenderer")) {
                target = getObj(getObj(obj, "richItemRenderer"), "content");
            }
            if (target == null) continue;

            VideoItem vid = null;
            if (target.has("videoRenderer")) {
                vid = parseVideoRendererObject(getObj(target, "videoRenderer"));
            } else if (target.has("gridVideoRenderer")) {
                vid = parseVideoRendererObject(getObj(target, "gridVideoRenderer"));
            } else if (target.has("reelItemRenderer")) {
                vid = parseReelItemRenderer(getObj(target, "reelItemRenderer"));
            } else if (target.has("shortsLockupViewModel")) {
                vid = parseShortsLockup(getObj(target, "shortsLockupViewModel"));
            }
            if (vid != null && !vid.getVideoId().isEmpty() && seenIds.add(vid.getVideoId())) {
                if (vid.getChannelId().isEmpty() && !defaultChannelId.isEmpty()) {
                    vid.setChannelId(defaultChannelId);
                }
                if (vid.getChannelTitle().isEmpty() && !defaultChannelTitle.isEmpty()) {
                    vid.setChannelTitle(defaultChannelTitle);
                }
                if (vid.getChannelAvatarUrl().isEmpty() && !defaultAvatar.isEmpty()) {
                    vid.setChannelAvatarUrl(defaultAvatar);
                }
                out.add(vid);
            }
        }
        return continuation;
    }

    private static void extractChaptersFromPanels(JsonArray panels, List<VideoChapter> out) {
        for (JsonElement pEl : panels) {
            if (!pEl.isJsonObject()) continue;
            JsonObject panel = getObj(pEl.getAsJsonObject(), "engagementPanelSectionListRenderer");
            if (panel == null) continue;
            JsonObject content = getObj(panel, "content");
            JsonObject macroList = getObj(content, "macroMarkersListRenderer");
            if (macroList == null) continue;
            JsonArray items = getArr(macroList, "contents");
            if (items == null) continue;
            for (JsonElement el : items) {
                if (!el.isJsonObject()) continue;
                JsonObject item = getObj(el.getAsJsonObject(), "macroMarkersListItemRenderer");
                if (item == null) continue;
                String title = extractText(getObj(item, "title"));
                String timeStr = extractText(getObj(item, "timeDescription"));
                long startMs = ChapterController.parseTimestampToMs(timeStr);
                if (startMs < 0L) {
                    JsonObject watchEp = getObj(getObj(item, "onTap"), "watchEndpoint");
                    if (watchEp != null && watchEp.has("startTimeSeconds")) {
                        startMs = watchEp.get("startTimeSeconds").getAsLong() * 1000L;
                    }
                }
                String thumb = extractLastThumbnailUrl(getObj(item, "thumbnail"));
                if (!title.isEmpty() && startMs >= 0L) {
                    out.add(new VideoChapter(title, startMs, thumb));
                }
            }
        }
    }

    private static void extractCommentsFromItemSection(JsonObject itemSec, List<CommentItem> out) {
        if (itemSec == null) return;
        JsonArray contents = getArr(itemSec, "contents");
        if (contents == null) return;
        for (JsonElement el : contents) {
            if (!el.isJsonObject()) continue;
            JsonObject obj = el.getAsJsonObject();
            if (obj.has("commentsEntryPointHeaderRenderer")) {
                JsonObject hdr = getObj(obj, "commentsEntryPointHeaderRenderer");
                JsonObject teaser = getObj(getObj(hdr, "contentRenderer"), "commentsEntryPointTeaserRenderer");
                if (teaser != null) {
                    String text = extractText(getObj(teaser, "teaserContent"));
                    if (!text.isEmpty()) {
                        out.add(new CommentItem("Bình luận nổi bật", "", text, ""));
                    }
                }
            } else if (obj.has("commentThreadRenderer")) {
                JsonObject cObj = getObj(getObj(getObj(obj, "commentThreadRenderer"), "comment"), "commentRenderer");
                if (cObj != null) {
                    String author = extractText(getObj(cObj, "authorText"));
                    String text = extractText(getObj(cObj, "contentText"));
                    String pub = extractText(getObj(cObj, "publishedTimeText"));
                    String likes = extractText(getObj(cObj, "voteCount"));
                    if (!text.isEmpty()) {
                        out.add(new CommentItem(author, pub, text, likes));
                    }
                }
            }
        }
    }

    private static void extractCommentsFromPanels(JsonArray panels, List<CommentItem> out) {
        for (JsonElement pEl : panels) {
            if (!pEl.isJsonObject()) continue;
            JsonObject panel = getObj(pEl.getAsJsonObject(), "engagementPanelSectionListRenderer");
            if (panel == null) continue;
            JsonArray sections = getArr(getObj(getObj(panel, "content"), "sectionListRenderer"), "contents");
            if (sections == null) continue;
            for (JsonElement sEl : sections) {
                if (sEl.isJsonObject() && sEl.getAsJsonObject().has("itemSectionRenderer")) {
                    extractCommentsFromItemSection(getObj(sEl.getAsJsonObject(), "itemSectionRenderer"), out);
                }
            }
        }
    }

    private static String extractLikeCountFromPrimaryInfo(JsonObject prim) {
        if (prim == null) return "";
        JsonArray buttons = getArr(getObj(getObj(prim, "videoActions"), "menuRenderer"), "topLevelButtons");
        if (buttons == null) return "";
        for (JsonElement bEl : buttons) {
            if (!bEl.isJsonObject()) continue;
            JsonObject btn = bEl.getAsJsonObject();
            JsonObject seg = getObj(btn, "segmentedLikeDislikeButtonViewModel");
            if (seg != null) {
                JsonObject toggle = getObj(getObj(getObj(seg, "likeButtonViewModel"), "likeButtonViewModel"),
                        "toggleButtonViewModel");
                String txt = optStr(getObj(getObj(getObj(toggle, "toggleButtonViewModel"), "defaultButtonViewModel"),
                        "buttonViewModel"), "title");
                if (!txt.isEmpty()) return txt;
            }
            JsonObject segOld = getObj(btn, "segmentedLikeDislikeButtonRenderer");
            if (segOld != null) {
                String txt = extractText(getObj(getObj(getObj(segOld, "likeButton"), "toggleButtonRenderer"), "defaultText"));
                if (!txt.isEmpty()) return txt;
            }
        }
        return "";
    }

    public static VideoItem parseVideoRendererObject(JsonObject v) {
        if (v == null) return null;
        String videoId = optStr(v, "videoId");
        if (videoId.isEmpty()) return null;

        String title = extractText(getObj(v, "title"));
        String channel = extractText(getObj(v, "ownerText"));
        if (channel.isEmpty()) channel = extractText(getObj(v, "shortBylineText"));
        if (channel.isEmpty()) channel = extractText(getObj(v, "longBylineText"));

        String channelId = extractBrowseIdFromRuns(getObj(v, "ownerText"));
        if (channelId.isEmpty()) channelId = extractBrowseIdFromRuns(getObj(v, "shortBylineText"));
        if (channelId.isEmpty()) channelId = extractBrowseIdFromRuns(getObj(v, "longBylineText"));

        String duration = extractText(getObj(v, "lengthText"));
        String views = extractText(getObj(v, "shortViewCountText"));
        if (views.isEmpty()) views = extractText(getObj(v, "viewCountText"));
        String published = extractText(getObj(v, "publishedTimeText"));

        String thumbUrl = extractLastThumbnailUrl(getObj(v, "thumbnail"));
        if (thumbUrl.isEmpty()) {
            thumbUrl = "https://i.ytimg.com/vi/" + videoId + "/hqdefault.jpg";
        }
        String channelAvatar = extractLastThumbnailUrl(getObj(v, "channelThumbnail"));
        if (channelAvatar.isEmpty()) {
            JsonObject ctwl = getObj(getObj(v, "channelThumbnailSupportedRenderers"), "channelThumbnailWithLinkRenderer");
            channelAvatar = extractLastThumbnailUrl(getObj(ctwl, "thumbnail"));
            if (channelId.isEmpty() && ctwl != null) {
                channelId = extractBrowseId(getObj(ctwl, "navigationEndpoint"));
            }
        }

        return new VideoItem(videoId, title, thumbUrl, channel, duration, views, channelAvatar, published, channelId);
    }

    private static VideoItem parseLockupViewModel(JsonObject lvm) {
        if (lvm == null) return null;
        String videoId = optStr(lvm, "contentId");
        if (videoId.length() != 11) return null;
        JsonObject metaVm = getObj(getObj(lvm, "metadata"), "lockupMetadataViewModel");
        String title = extractText(getObj(metaVm, "title"));
        String channel = "";
        String views = "";
        JsonArray rows = getArr(getObj(getObj(metaVm, "metadata"), "contentMetadataViewModel"), "metadataRows");
        if (rows != null) {
            for (int i = 0; i < rows.size(); i++) {
                JsonArray parts = getArr(rows.get(i).isJsonObject() ? rows.get(i).getAsJsonObject() : null, "metadataParts");
                if (parts == null) continue;
                for (JsonElement pEl : parts) {
                    String t = extractText(getObj(pEl.isJsonObject() ? pEl.getAsJsonObject() : null, "text"));
                    if (t.isEmpty()) continue;
                    if (channel.isEmpty()) {
                        channel = t;
                    } else if (views.isEmpty()) {
                        views = t;
                    }
                }
            }
        }
        String thumb = "https://i.ytimg.com/vi/" + videoId + "/hqdefault.jpg";
        return new VideoItem(videoId, title, thumb, channel, "", views, "", "", "");
    }

    private static VideoItem parseReelItemRenderer(JsonObject reel) {
        if (reel == null) return null;
        String videoId = optStr(reel, "videoId");
        if (videoId.isEmpty()) return null;
        String title = extractText(getObj(reel, "headline"));
        String views = extractText(getObj(reel, "viewCountText"));
        String thumb = extractLastThumbnailUrl(getObj(reel, "thumbnail"));
        if (thumb.isEmpty()) thumb = "https://i.ytimg.com/vi/" + videoId + "/hqdefault.jpg";
        return new VideoItem(videoId, title, thumb, "", "Shorts", views, "", "", "");
    }

    private static VideoItem parseShortsLockup(JsonObject slvm) {
        if (slvm == null) return null;
        String videoId = optStr(getObj(getObj(getObj(slvm, "onTap"), "innertubeCommand"), "reelWatchEndpoint"), "videoId");
        if (videoId.isEmpty()) return null;
        String title = extractText(getObj(getObj(slvm, "overlayMetadata"), "primaryText"));
        String views = extractText(getObj(getObj(slvm, "overlayMetadata"), "secondaryText"));
        String thumb = extractSourcesLastUrl(getObj(slvm, "thumbnail"));
        if (thumb.isEmpty()) thumb = "https://i.ytimg.com/vi/" + videoId + "/hqdefault.jpg";
        return new VideoItem(videoId, title, thumb, "", "Shorts", views, "", "", "");
    }

    private static String extractBrowseId(JsonObject navEndpoint) {
        if (navEndpoint == null) return "";
        return optStr(getObj(navEndpoint, "browseEndpoint"), "browseId");
    }

    private static String extractBrowseIdFromRuns(JsonObject textObj) {
        JsonArray runs = getArr(textObj, "runs");
        if (runs == null) return "";
        for (JsonElement el : runs) {
            if (!el.isJsonObject()) continue;
            String id = extractBrowseId(getObj(el.getAsJsonObject(), "navigationEndpoint"));
            if (!id.isEmpty()) return id;
        }
        return "";
    }

    private static String extractLastThumbnailUrl(JsonObject thumbObj) {
        JsonArray arr = getArr(thumbObj, "thumbnails");
        if (arr == null || arr.size() == 0) return "";
        JsonElement last = arr.get(arr.size() - 1);
        return last.isJsonObject() ? optStr(last.getAsJsonObject(), "url") : "";
    }

    private static String extractSourcesLastUrl(JsonObject imgObj) {
        JsonArray arr = getArr(imgObj, "sources");
        if (arr == null || arr.size() == 0) return "";
        JsonElement last = arr.get(arr.size() - 1);
        return last.isJsonObject() ? optStr(last.getAsJsonObject(), "url") : "";
    }

    private static String extractText(JsonObject obj) {
        if (obj == null) return "";
        if (obj.has("content") && obj.get("content").isJsonPrimitive()) {
            return obj.get("content").getAsString().trim();
        }
        if (obj.has("simpleText") && obj.get("simpleText").isJsonPrimitive()) {
            return obj.get("simpleText").getAsString().trim();
        }
        JsonArray runs = getArr(obj, "runs");
        if (runs != null) {
            StringBuilder sb = new StringBuilder();
            for (JsonElement el : runs) {
                if (el.isJsonObject() && el.getAsJsonObject().has("text")
                        && !el.getAsJsonObject().get("text").isJsonNull()) {
                    sb.append(el.getAsJsonObject().get("text").getAsString());
                }
            }
            return sb.toString().trim();
        }
        return "";
    }

    private static JsonObject getObj(JsonObject parent, String key) {
        if (parent == null || !parent.has(key) || !parent.get(key).isJsonObject()) {
            return null;
        }
        return parent.getAsJsonObject(key);
    }

    private static JsonArray getArr(JsonObject parent, String key) {
        if (parent == null || !parent.has(key) || !parent.get(key).isJsonArray()) {
            return null;
        }
        return parent.getAsJsonArray(key);
    }

    private static String optStr(JsonObject obj, String key) {
        if (obj == null || !obj.has(key) || !obj.get(key).isJsonPrimitive()) {
            return "";
        }
        return obj.get(key).getAsString().trim();
    }
}
