import SwiftUI
import Foundation

/// The explorer, laid out like the reference: wordmark and two circular actions,
/// a full-width category control, a compact serving control, one featured card,
/// then the recipe list. The floating pill nav is added by `RootView`.
struct Explorer: View {
    let recipes: [Recipe]
    var onAddRecipe: () -> Void = {}

    @State private var category: Category?
    @State private var temperature: Temperature?
    @State private var searching = false
    @State private var search = ""

    @Environment(LibraryStore.self) private var library
    @Environment(AccountStore.self) private var account
    @Environment(BrewStore.self) private var brew

    private var favorites: Set<String> { library.favorites }

    private var results: [Recipe] {
        (recipes + library.recipes).filter { recipe in
            (category == nil || recipe.category == category)
                && (temperature == nil || recipe.temperature == temperature)
                && (search.isEmpty
                    || recipe.title.localizedCaseInsensitiveContains(search)
                    || recipe.summary.localizedCaseInsensitiveContains(search))
        }
    }

    private var featured: Recipe? { results.first }
    private var listed: [Recipe] { Array(results.dropFirst()) }

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: CuppaLayout.cardGap) {
                header
                    .padding(.bottom, CuppaLayout.headerBottomGap)

                if searching {
                    searchField
                        .padding(.bottom, CuppaLayout.headerBottomGap)
                }

                CuppaSegmentedControl(
                    options: [nil, .espresso, .pourOver],
                    label: { $0?.label ?? "All" },
                    selection: $category
                )
                .padding(.bottom, CuppaLayout.sectionGap - CuppaLayout.cardGap)

                HStack {
                    Spacer(minLength: 0)
                    CuppaSegmentedControl(
                        options: [nil, .hot, .iced],
                        label: { $0.map { $0.rawValue.capitalized } ?? "All" },
                        selection: $temperature,
                        compact: true
                    )
                    Spacer(minLength: 0)
                }
                .padding(.bottom, CuppaLayout.sectionGap - CuppaLayout.cardGap)

                if let featured {
                    FeaturedRecipeCard(
                        recipe: featured,
                        favorite: favorites.contains(featured.id),
                        onStart: { start(featured) },
                        onToggleFavorite: { toggleFavorite(featured) }
                    )
                }

                if results.isEmpty {
                    Text("No recipes match these filters.")
                        .cuppaType(CuppaType.body)
                        .foregroundStyle(CuppaPalette.mutedInk)
                        .frame(maxWidth: .infinity, alignment: .leading)
                        .padding(.vertical, 24)
                }

                ForEach(listed) { recipe in
                    ZStack(alignment: .topTrailing) {
                        NavigationLink {
                            RecipeDetail(recipe: recipe)
                        } label: {
                            RecipeListCard(recipe: recipe)
                        }
                        .buttonStyle(CuppaPressStyle(scale: 0.985))

                        Button {
                            toggleFavorite(recipe)
                        } label: {
                            Image(systemName: favorites.contains(recipe.id) ? "heart.fill" : "heart")
                                .font(.system(size: 14, weight: .semibold))
                                .foregroundStyle(favorites.contains(recipe.id)
                                                 ? CuppaPalette.accentInk
                                                 : CuppaPalette.mutedInk)
                                .frame(width: 44, height: 44)
                                .contentShape(Rectangle())
                        }
                        .buttonStyle(CuppaPressStyle(scale: 0.9))
                        .padding(6)
                        .accessibilityLabel((favorites.contains(recipe.id) ? "Unfavorite " : "Favorite ")
                                            + recipe.title)
                    }
                }
            }
            .padding(.horizontal, CuppaLayout.pageMargin)
            .padding(.top, 8)
            .padding(.bottom, 20)
        }
        .scrollIndicators(.hidden)
        .cuppaBackdrop()
        .toolbar(.hidden, for: .navigationBar)
    }

    private var header: some View {
        HStack(alignment: .center, spacing: CuppaLayout.headerActionGap) {
            Text("Cuppa")
                .cuppaType(CuppaType.wordmark)
                .foregroundStyle(CuppaPalette.ink)
                .accessibilityAddTraits(.isHeader)
            Spacer(minLength: 8)
            GlassIconButton(systemName: "plus", label: "Add recipe", action: onAddRecipe)
            GlassIconButton(systemName: "magnifyingglass", label: "Search") {
                withAnimation(.easeOut(duration: 0.14)) { searching.toggle() }
                if !searching { search = "" }
            }
        }
        // The sample's discs sit on the page margin; each 48-unit tap frame
        // carries transparent padding around its 38-unit face, so pull the
        // trailing edge back out by that padding.
        .padding(.trailing, -(CuppaLayout.headerTap - CuppaLayout.headerDisc) / 2)
    }

    private var searchField: some View {
        HStack(spacing: 8) {
            Image(systemName: "magnifyingglass")
                .foregroundStyle(CuppaPalette.mutedInk)
            TextField("Search recipes", text: $search)
                .font(.custom("Manrope-Regular", size: 16, relativeTo: .body))
                .foregroundStyle(CuppaPalette.ink)
                .tint(CuppaPalette.accentInk)
                .textInputAutocapitalization(.never)
                .autocorrectionDisabled()
        }
        .padding(.horizontal, 16)
        .padding(.vertical, 12)
        .cuppaGlass(.surface)
    }

    private func toggleFavorite(_ recipe: Recipe) {
        library.toggleFavorite(recipe.id)
        account.pushAfterLocalWrite(library: library)
    }

    private func start(_ recipe: Recipe) {
        brew.prepare(recipe, dose: Int((recipe.doseGrams * 10).rounded()))
        brew.presented = true
    }
}
