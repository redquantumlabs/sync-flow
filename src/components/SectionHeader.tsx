import React from 'react';
import { StyleSheet, Text, View } from 'react-native';
import { Button } from 'react-native-paper';
import { useAppTheme } from '../context/ThemeContext';

interface SectionHeaderProps {
  title: string;
  actionLabel?: string;
  onAction?: () => void;
}

export function SectionHeader({
  title,
  actionLabel,
  onAction,
}: SectionHeaderProps) {
  const { palette } = useAppTheme();

  return (
    <View style={styles.row}>
      <Text style={[styles.title, { color: palette.textPrimary }]}>{title}</Text>
      {actionLabel && onAction ? (
        <Button compact mode="text" onPress={onAction}>
          {actionLabel}
        </Button>
      ) : null}
    </View>
  );
}

const styles = StyleSheet.create({
  row: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
    marginTop: 6,
  },
  title: {
    fontSize: 16,
    fontWeight: '700',
  },
});
