/** Only provider-owned Kakao place links are allowed in chat evidence. */
export function safeKakaoPlaceUrl(value) {
  try {
    const url = new URL(String(value));
    return ['https:', 'http:'].includes(url.protocol) &&
      url.hostname === 'place.map.kakao.com' &&
      !url.username &&
      !url.password &&
      !url.port
      ? url.href
      : '';
  } catch {
    return '';
  }
}

/** Convert untrusted provider evidence into plain data; Vue escapes it during rendering. */
export function normalizeYutoEvidence(evidence = []) {
  const places = new Map();
  let incomplete = false;
  for (const item of evidence) {
    if (!item?.success) {
      incomplete = true;
      continue;
    }
    incomplete ||= Boolean(item.result?.partial || item.result?.truncated);
    for (const place of Array.isArray(item.result?.places) ? item.result.places.slice(0, 10) : []) {
      places.set(place.id, {
        title: String(place.title ?? ''),
        address: String(place.address ?? ''),
        placeUrl: safeKakaoPlaceUrl(place.placeUrl),
      });
    }
  }
  return { incomplete, places: [...places.values()].slice(0, 10) };
}
