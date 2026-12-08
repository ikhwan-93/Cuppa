import Foundation

/// What one arrival merge did, counted for the summary the tests pin.
struct ArrivalSummary: Sendable, Equatable {
    var recipesAdded = 0
    var recipesChanged = 0
    var favoritesAdded = 0
    var deletionsHonoured = 0
}

/// The merged library plus what arrived.
struct ArrivalResult: Sendable {
    var merged: LibrarySnapshot
    var summary: ArrivalSummary
}

/// The spec's merge, applied silently on sign-in and on each pull.
///
/// - Same id on both sides: the later `updatedAt` wins; an exact tie keeps the
///   device copy so a pull never churns the revision.
/// - A record on only one side is added, never removed, on the first merge.
/// - Favorites are the union, limited to ids either side can resolve.
/// - An account-side deletion is honoured only for an id in `syncedIds`: the
///   device has seen that record on the account, so its absence there is a
///   deletion. An unseen local record is kept, because the device cannot know a
///   deletion was meant for it.
enum ArrivalMerge {
    static let maximumRecipes = 500
    static let maximumFavorites = 1500

    static func merge(local: LibrarySnapshot, remote: LibraryRecord,
                      syncedIds: Set<String>, curatedIds: [String] = []) throws -> ArrivalResult {
        var merged = local.recipes
        var index: [String: Int] = [:]
        for (position, recipe) in merged.enumerated() { index[recipe.id] = position }

        var added = 0
        var changed = 0

        for incoming in remote.recipes {
            if let position = index[incoming.id] {
                if (incoming.updatedAt ?? "") > (merged[position].updatedAt ?? "") {
                    merged[position] = incoming
                    changed += 1
                }
            } else {
                index[incoming.id] = merged.count
                merged.append(incoming)
                added += 1
            }
        }

        // A record the device has seen on the account, now absent there, was
        // deleted on the account; remove it and its favorite with it.
        let remoteIds = Set(remote.recipes.map(\.id))
        let deleted = Set(merged.map(\.id).filter { syncedIds.contains($0) && !remoteIds.contains($0) })
        if !deleted.isEmpty { merged.removeAll { deleted.contains($0.id) } }

        var known = Set(curatedIds)
        for recipe in merged { known.insert(recipe.id) }

        var favorites = local.favoriteIds.filter { !deleted.contains($0) }
        var seen = Set(favorites)
        var favoritesAdded = 0
        for id in remote.favoriteIds where !deleted.contains(id) && !seen.contains(id) {
            guard known.contains(id) else { continue }
            seen.insert(id)
            favorites.append(id)
            favoritesAdded += 1
        }

        guard merged.count <= maximumRecipes else {
            throw ValidationError(code: "limit_exceeded", path: "/recipes")
        }
        guard favorites.count <= maximumFavorites else {
            throw ValidationError(code: "limit_exceeded", path: "/favoriteIds")
        }

        merged.sort {
            ($0.updatedAt ?? "") == ($1.updatedAt ?? "") ? $0.id < $1.id : ($0.updatedAt ?? "") > ($1.updatedAt ?? "")
        }
        return ArrivalResult(
            merged: LibrarySnapshot(recipes: merged, favoriteIds: favorites),
            summary: ArrivalSummary(recipesAdded: added, recipesChanged: changed,
                                    favoritesAdded: favoritesAdded, deletionsHonoured: deleted.count))
    }
}
