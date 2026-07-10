# UI & Navigation Rules

## Sub-Screen Standard (App Bar)

All sub-screens (e.g., Help Center, Feedback, Report Issue, Contact Us, Privacy Policy, Reset PIN) must follow a specific app bar layout to ensure consistency and ease of navigation:

1.  **Centered Title**: A concise, bold screen header/title must be placed in the middle of the app bar using `CenterAlignedTopAppBar`.
2.  **Far Left (Navigation Icon)**: The "breadcrumb" menu button (using `Icons.Default.Menu`) must persist on the far left. This reinforces the app's structural hierarchy.
3.  **Far Right (Actions)**: The "Back" button (using `Icons.AutoMirrored.Filled.ArrowBack`) must be placed on the far right of the app bar. This provides a consistent exit point from auxiliary flows.
4.  **Context-Aware Return**: When a sub-screen is launched from a context menu, it must "remember" the specific main screen (Portfolio, Loans, Reports, etc.) that was active. The back button must return the user to that specific screen rather than a default home screen.
5.  **Theme Consistency**: The app bar background must match `MaterialTheme.colorScheme.background`. Icons should be tinted appropriately (e.g., `primary` for the action-oriented back button).

### Implementation Reference

Use the `SupportScreenWrapper` in `SupportScreens.kt` and ensure the navigation state in `MainActivity.kt` tracks the `lastMainScreen`.

```kotlin
// Example in MainActivity.kt
var lastMainScreen by remember { mutableStateOf(Screen.Dashboard) }

// Capture the main screen state
if (currentScreen in listOf(Screen.Dashboard, Screen.Loans, Screen.Reports...)) {
    lastMainScreen = currentScreen
}

// Return to it from sub-screens
Screen.Help -> HelpScreen(onBack = { currentScreen = lastMainScreen })
```
