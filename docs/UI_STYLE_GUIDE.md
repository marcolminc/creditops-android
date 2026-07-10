# UI Style Guide

## Card and Content Styling
To maintain consistency across the app (especially matching the Portfolio/Dashboard screen), follow these rules for content cards and containers:

- **Use Outlines instead of Shadows**: Avoid using elevation-based shadows for cards. Instead, use `OutlinedCard` or a border stroke.
- **Border Specification**: 
    - Width: `1.dp`
    - Color: `MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)`
- **Corner Radius**: Standardize on `RoundedCornerShape(16.dp)` for content cards and input fields.
- **Backgrounds**: Use `MaterialTheme.colorScheme.surface` for cards to ensure they stand out against the `background` color.

## Empty States
- **Design**: Use a centered layout with a large circular icon background (`surfaceVariant` with `0.3f` alpha).
- **Typography**: 
    - Title: `headlineSmall` (Bold)
    - Subtitle: `bodyLarge` (50% opacity)
- **Call to Action**: Provide a primary button (pill-shaped) if the user can take an action to populate the list.
- **FAB Visibility**: Hide the Floating Action Button when the empty state is visible to avoid redundancy with the primary "Add" button.

## Production Loading & Skeleton Design
To provide a smooth, "flash-free" user experience during data fetching:

- **Hoist Loading State**: Manage "initial load" states (e.g., `dashboardLoaded`, `customersLoaded`) at a higher level (like `MainActivity` or a `ViewModel`) to cache the fact that data has been fetched.
- **Skip Skeleton on Cache**: If data is already present or the screen has been loaded before, skip the skeleton state entirely for instantaneous transitions.
- **Skeleton Shimmer**: Use the `SkeletonBox` component (from `CommonUI.kt`) to create shimmering placeholders that match the final layout's structure (e.g., circles for stats, rounded cards for list items).
- **Layout Stability**: Keep static headers (like greeting text or search bars) visible during the loading state to prevent UI jumping once data arrives.
- **Conditional FAB**: Ensure primary action buttons (like FABs) only appear after the loading skeleton is replaced by real content.
- **Timing**: In production, loading states should be driven by actual data availability rather than hardcoded timers. Use `LaunchedEffect` with state checks to switch from skeleton to content as soon as the API response is processed.
