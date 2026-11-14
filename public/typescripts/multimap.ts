export class MultiMap<K, V> {
  private readonly map = new Map<K, V[]>()

  get(key: K): readonly V[] {
    return this.map.get(key) ?? []
  }

  add(key: K, value: V): void {
    if (this.map.has(key).isFalse())
      this.map.set(key, [])
    this.map.custom_get_or_throw(key).push(value)
  }

  delete(key: K, value: V): boolean {
    const bucket = this.map.get(key)
    if (bucket === undefined)
      return false
    const index = bucket.indexOf(value)
    if (index === -1)
      return false
    bucket.splice(index, 1)
    if (bucket.length === 0)
      this.map.delete(key)
    return true
  }
}