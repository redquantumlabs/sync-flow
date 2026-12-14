module.exports = {
  preset: '@react-native/jest-preset',
  transformIgnorePatterns: [
    'node_modules/(?!(@react-native|react-native|@react-navigation|react-native-paper|react-native-vector-icons|react-native-screens|react-native-safe-area-context)/)',
  ],
};
