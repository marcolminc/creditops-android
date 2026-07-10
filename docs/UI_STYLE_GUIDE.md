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
