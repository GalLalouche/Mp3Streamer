import {Duration, Percentage} from "./common_types.js"
import {Events, PlayerEvent, PlayerEvents, TimeUpdate} from "./events.js"
import {HtmlPlayer} from "./html_player.js"
import {Song} from "./media.js"
import {Player} from "./player.js"
import * as PlayerGUI from "./player_gui.js"
import {Volume} from "./volume.js"

export function makePlayer(): Player {
  const player = HtmlPlayer.create()
  const volume: ReplayGainAwareVolume = new ReplayGainAwareVolume()

  const result = new class extends Player {
    override currentTime(): Duration {return player.currentTime()}
    override getVolume(): Volume {return volume.getGuiVolume()}
    override isPaused(): boolean {return player.isPaused()}
    override async load(song: Song): Promise<void> {
      await player.load(song)
      player.setVolume(volume.setPeak(song.trackGain))
    }
    override percentageOfSongPlayed(): Percentage {return player.percentageOfSongPlayed()}
    override duration(): Duration {return player.duration()}
    override playCurrentSong(): Promise<void> {
      PlayerGUI.setIsPlaying()
      return player.playCurrentSong()
    }
    override pause(): void {
      player.pause()
      PlayerGUI.setIsStopped()
    }
    override setVolume(v: Volume): void {
      player.setVolume(volume.setManualVolume(v))
      PlayerGUI.updateVolume(v)
    }
    override skipTo(duration: Duration): void {return player.skipTo(duration)}
    override stop(): void {
      player.stop()
      PlayerGUI.setIsStopped()
    }
    override listen(callback: (pe: PlayerEvent) => void): void {player.listen(callback)}
    override unlisten(callback: (pe: PlayerEvent) => void): void {player.unlisten(callback)}
  }
  result.setVolume(volume.replayGainAdjustedVolume())

  result.listen((pe: PlayerEvent) => {
    if (pe instanceof TimeUpdate)
      PlayerGUI.updatePosition({
        current: result.currentTime(),
        total: result.duration(),
      })
    if (pe instanceof Song) {
      PlayerGUI.setCurrentSong(pe)
      PlayerGUI.updatePosition({
        current: Duration.ZERO,
        total: pe.duration,
      })
    }
    Events.publish(PlayerEvents, pe)
  })
  return result
}

class ReplayGainAwareVolume {
  private static readonly DEFAULT_GAIN = -10.0
  // Used so even if the GUI volume is set to 100%, the actual volume will be low to allow growth
  // due to replay gain.
  private static readonly VOLUME_COEFFICIENT = 0.4

  // The volume that was preset by the user and is presented in the GUI.
  private guiVolume: Percentage = Percentage.fromMax100(50)
  private currentGain: number = ReplayGainAwareVolume.DEFAULT_GAIN

  setManualVolume(v: Volume): Volume {
    this.guiVolume = v.percentage()
    return this.replayGainAdjustedVolume()
  }
  setPeak(trackGain: number): Volume {
    this.currentGain = trackGain
    return this.replayGainAdjustedVolume()
  }
  replayGainAdjustedVolume(): Volume {
    const adjusted = this.guiVolume.zeroToHundred() * ReplayGainAwareVolume.VOLUME_COEFFICIENT
    const afterGain = adjusted * this.calculateVolumeCoefficientFromGain()
    return new Volume(Percentage.fromMax100(Math.min(afterGain, 100)))
  }
  getGuiVolume(): Volume {
    return new Volume(this.guiVolume)
  }

  private calculateVolumeCoefficientFromGain(): number {return Math.pow(2, this.currentGain / 10.0)}
}

