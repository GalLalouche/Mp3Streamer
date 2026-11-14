/* A generic pubsub system. Uncoupled to any one system or another. */
// FIXME this was copy pasted from an agent with A LOT of extra explanation. Clean it up.
import {MultiMap} from "./multimap.js"

declare const payloadType: unique symbol
// `unique symbol` means this is the type of one specific symbol,
// so it can identify one specific property in a type.

/** Typesafe marker for a pubsub topic. */
export type Topic<T> = {
  readonly key: symbol
  readonly [payloadType]: (value: T) => T
  // `[payloadType]` names a property using the special symbol above.
  // This property is a compile-time marker tying this Topic to T; It isn't actually added to the
  // runtime object.
}

/** Factory method for the above. */
export function topic<T>(name: string): Topic<T> {
  return {key: Symbol(name)} as Topic<T>
}

export interface Unsubscribe {
  unsubscribe(): void
}

/** A generic PubSub, supporting multiple topics and multiple listeners per topic. */
export class PubSub {
  private readonly listeners = new MultiMap<symbol, (value: any) => MaybePromise<void>>()

  listen<T>(topic: Topic<T>, f: (t: T) => MaybePromise<void>): Unsubscribe {
    this.listeners.add(topic.key, f)
    return {unsubscribe: () => this.listeners.delete(topic.key, f)}
  }

  unlisten<T>(topic: Topic<T>, f: (t: T) => MaybePromise<void>): void {
    this.listeners.delete(topic.key, f)
  }

  /** Returns a promise that is resolved when all listeners have finished processing the event. */
  async publish<T>(topic: Topic<T>, value: NoInfer<T>): Promise<void> {
    return Promise.all(this.listeners.get(topic.key).map(f => f(value))).void()
  }
}

