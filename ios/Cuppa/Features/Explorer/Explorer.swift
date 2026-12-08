import SwiftUI

struct Explorer: View {
    let recipes: [Recipe]
    @State private var category: Category?
    @State private var temperature: Temperature?
    @State private var favoritesOnly = false
    @Environment(LibraryStore.self) private var library
    @Environment(AccountStore.self) private var account
    private var favorites: Set<String> { library.favorites }
    @Environment(\.dynamicTypeSize) private var textSize

    private var results: [Recipe] {
        (recipes + library.recipes).filter { (category == nil || category == $0.category) &&
            (temperature == nil || temperature == $0.temperature) && (!favoritesOnly || favorites.contains($0.id)) }
    }
    private var unfiltered: Bool { category == nil && temperature == nil && !favoritesOnly }

    var body: some View {
        GeometryReader { geometry in
            let width = geometry.size.width
            ScrollView {
                VStack(alignment: .leading, spacing: 20) {
                    if unfiltered, let recipe = recipes.first(where: { $0.id == "hoffmann-ultimate-v60" }) {
                        Text("Featured recipe").font(.caption).accessibilityAddTraits(.isHeader)
                        NavigationLink { RecipeDetail(recipe: recipe) } label: {
                            Label(recipe.title, systemImage: "cup.and.saucer").font(.custom("PlayfairDisplay-Medium", size: 28, relativeTo: .title))
                        }
                    }
                    Picker("Category", selection: $category) {
                        Text("All").tag(nil as Category?)
                        ForEach(Category.allCases, id: \.self) { Text($0.label).tag(Optional($0)) }
                    }
                    Picker("Serving", selection: $temperature) {
                        Text("All").tag(nil as Temperature?)
                        ForEach(Temperature.allCases, id: \.self) { Text($0.rawValue.capitalized).tag(Optional($0)) }
                    }
                    Toggle("Favorites only", isOn: $favoritesOnly)
                    if !unfiltered { Button("Clear filters") { category = nil; temperature = nil; favoritesOnly = false } }
                    Text("\(results.count) recipes").font(.headline)
                    if results.isEmpty { Text(favoritesOnly && favorites.isEmpty ? "No favorites yet." : "No recipes match these filters.") }
                    LazyVGrid(columns: Array(repeating: GridItem(.flexible(), alignment: .topLeading), count: textSize.isAccessibilitySize || width < 600 ? 1 : width < 960 ? 2 : 3), alignment: .leading, spacing: 20) {
                        ForEach(results) { recipe in
                            VStack(alignment: .leading, spacing: 8) {
                                Divider()
                                NavigationLink { RecipeDetail(recipe: recipe) } label: {
                                    VStack(alignment: .leading, spacing: 6) {
                                        Text(recipe.temperature.rawValue.capitalized + " · " + recipe.category.label).font(.caption)
                                        Text(recipe.title).font(.custom("PlayfairDisplay-SemiBold", size: 22, relativeTo: .title2))
                                        Text(recipe.summary).font(.custom("Manrope-Regular", size: 16, relativeTo: .body))
                                    }.accessibilityElement(children: .combine)
                                }.buttonStyle(.plain)
                                Button { library.toggleFavorite(recipe.id); account.pushAfterLocalWrite(library: library) } label: {
                                    Image(systemName: favorites.contains(recipe.id) ? "heart.fill" : "heart").frame(minWidth: 44, minHeight: 44)
                                }.accessibilityLabel((favorites.contains(recipe.id) ? "Unfavorite " : "Favorite ") + recipe.title)
                                    .disabled(!library.available)
                            }
                        }
                    }
                }.padding(width < 600 ? 16 : 24).frame(maxWidth: 1280)
                    .pickerStyle(.menu)
            }
        }
    }
}
