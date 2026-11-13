// A very simple module, showing the latest albums, so it can be easily added to the playlist.

import * as API from "./api.js"
import * as DataApi from "./data_api.js"
import {gplaylist} from "./globals.js"
import {Album} from "./media.js"

export async function addNextNewAlbum(): Promise<void> {
  if (isQueueNonEmpty) { // If the queue isn't empty, dequeue first for faster update time.
    await dequeue()
    await updateLatestAlbum()
  } else {
    await updateLatestAlbum()
    await dequeue()
  }
}

export async function updateLatestAlbum(): Promise<void> {
  setFetchingText()
  updateAlbums(await forceUpdate())
}

function setFetchingText(): void {
  write("Fetching last albums...")
}

const prefix = "last_albums"

async function updateLastAlbums(): Promise<void> {
  setFetchingText()
  updateAlbums(await getLastAlbums())
}

async function getLastAlbums(): Promise<Album[]> {
  return API.get(prefix).then(e => e as Album[])
}

async function forceUpdate(): Promise<Album[]> {
  return $.post(prefix + "/update").toPromise()
}

const ADD = "plus"
const SKIP = "step-forward"

function write(text: string): JQuery<HTMLElement> {
  return $("#last_album").empty().append(span(text))
}

let isQueueNonEmpty: boolean = false

function updateAlbums(albums: Album[]): void {
  $("#last_album").find("span").custom_remove_tooltip()
  if (albums.custom_isEmpty()) {
    write("No new albums")
    return
  }
  const firstAlbum = albums[0]
  isQueueNonEmpty = true
  const extraLength = albums.length - 1
  const extra = albums.length > 1 ? ` (+ ${extraLength} more)` : ""
  const formatAlbum = (album: Album) => `${album.artistName}: ${album.title}`
  const text = `${icon(ADD)} ${icon(SKIP)} ${formatAlbum(firstAlbum)}${extra}`
  console.log(`Updating last album: '${text}'`)
  const albumElement = write(text)
  albumElement.find(".fa-" + ADD).on("click", (() => dequeue())).custom_tooltip("Add to playlist")
  albumElement.find(".fa-" + SKIP).on("click", (() => skip())).custom_tooltip("Drop from queue (do not add to playlist)")
  if (albumElement.custom_overflown() || extra.custom_nonEmpty()) {
    const formatted = albums.map(formatAlbum)
    const maybeCount = extraLength > 1 ? `${extraLength} more;` : ""
    const extraOverflowText = albums.length > 1 ? ` (+${maybeCount} ${formatted.slice(1).join(", ")})` : ""
    albumElement.custom_tooltip(`${formatted[0]}${extraOverflowText}`)
  }
}

async function dequeue(): Promise<void> {
  return dequeueAux(album =>
    DataApi.getAlbum(album.dir).then(e => gplaylist.add(e).void()))
}

function skip(): void {
  // We don't use async here so skip doesn't wait for dequeue to end.
  confirmDialog("skip next album", () => dequeueAux(async () => { }))
}

async function dequeueAux(f: (a: Album) => Promise<void>): Promise<void> {
  try {
    const [head, tail] = await $.post(prefix + "/dequeue").toPromise()
    await f(head)
    isQueueNonEmpty = tail.custom_nonEmpty()
    return updateLatestAlbum()
  } catch (e) {
    console.log(e)
  }
}

$(function () {
  // noinspection JSIgnoredPromiseFromCall
  updateLastAlbums()
})
